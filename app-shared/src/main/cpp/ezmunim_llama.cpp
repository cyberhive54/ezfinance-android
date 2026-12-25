// JNI bridge between LlamaCppLocalEngine.kt and the llama.cpp runtime.
//
// Contract (see LocalInferenceEngine.kt):
// - nativeChat(modelPath, contextSize, requestJson) -> OpenAI-compatible JSON string.
//   requestJson: {"messages":[OpenAI-format messages],"tools":[OpenAI function tools],"maxTokens":N}
// - nativeCancel() -> cooperative cancellation flag checked inside decode loops.
// - nativeClose()  -> releases the loaded model/context.
//
// Everything runs on the Kotlin IO dispatcher; one process-wide session is guarded by a mutex.

#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <atomic>
#include <cstdio>
#include <cstring>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#include "llama.h"
#include "chat.h"

#include <nlohmann/json.hpp>

using json = nlohmann::json;

namespace {

std::mutex g_mutex;
std::atomic<bool> g_cancel{false};

struct Session {
    std::string model_path;
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    common_chat_templates_ptr templates;
    int ctx_size = 0;
};

Session g_session;

void log_callback(enum ggml_log_level level, const char * text, void * /*user_data*/) {
    if (level >= GGML_LOG_LEVEL_ERROR) {
        __android_log_print(ANDROID_LOG_ERROR, "ezmunim_llama", "%s", text);
    }
}

void ensure_backend() {
    static std::once_flag once;
    std::call_once(once, []() {
        llama_log_set(log_callback, nullptr);
        llama_backend_init();
    });
}

std::string error_json(const std::string & message) {
    json out;
    out["error"] = {{"message", message}};
    return out.dump();
}

int usable_threads() {
    const unsigned hw = std::thread::hardware_concurrency();
    return static_cast<int>(std::clamp(hw == 0 ? 4u : hw, 1u, 4u));
}

void free_session() {
    if (g_session.ctx != nullptr) {
        llama_free(g_session.ctx);
        g_session.ctx = nullptr;
    }
    if (g_session.model != nullptr) {
        llama_model_free(g_session.model);
        g_session.model = nullptr;
    }
    g_session.templates.reset();
    g_session.model_path.clear();
    g_session.ctx_size = 0;
}

bool ensure_session(const std::string & model_path, int ctx_size) {
    if (g_session.model != nullptr && g_session.model_path == model_path && g_session.ctx != nullptr &&
        g_session.ctx_size == ctx_size) {
        return true;
    }
    free_session();

    llama_model_params model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0;
    g_session.model = llama_model_load_from_file(model_path.c_str(), model_params);
    if (g_session.model == nullptr) {
        return false;
    }

    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx = static_cast<uint32_t>(ctx_size);
    ctx_params.n_batch = 512;
    ctx_params.n_ubatch = 512;
    ctx_params.n_threads = usable_threads();
    ctx_params.n_threads_batch = usable_threads();
    ctx_params.no_perf = true;
    ctx_params.abort_callback = [](void *) -> bool { return g_cancel.load(); };
    ctx_params.abort_callback_data = nullptr;

    g_session.ctx = llama_init_from_model(g_session.model, ctx_params);
    if (g_session.ctx == nullptr) {
        free_session();
        return false;
    }
    g_session.templates = common_chat_templates_init(g_session.model, "", "", "");
    g_session.model_path = model_path;
    g_session.ctx_size = ctx_size;
    return true;
}

void fill_batch(llama_batch_ext * batch, const llama_token * tokens, int n, int pos0, bool logits_last) {
    llama_batch_ext_clear(batch);
    for (int i = 0; i < n; ++i) {
        const int32_t idx = llama_batch_ext_add_token(batch, 0, tokens[i]);
        const llama_pos pos = pos0 + i;
        llama_batch_ext_set_pos(batch, idx, &pos);
        if (logits_last && i == n - 1) {
            llama_batch_ext_set_output_logits(batch, idx, true);
        }
    }
}

std::string jstring_to_string(JNIEnv * env, jstring value) {
    if (value == nullptr) {
        return {};
    }
    const char * chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) {
        return {};
    }
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_ezfinance_app_data_munim_LlamaCppLocalEngine_nativeChat(
    JNIEnv * env, jobject /*thiz*/, jstring model_path_j, jint context_size, jstring request_j) {
    const std::string model_path = jstring_to_string(env, model_path_j);
    const std::string request_text = jstring_to_string(env, request_j);
    g_cancel.store(false);

    std::string result;
    {
        std::lock_guard<std::mutex> lock(g_mutex);
        try {
            ensure_backend();
            const json root = json::parse(request_text, nullptr, false);
            if (root.is_discarded() || !root.is_object()) {
                result = error_json("Local request was not a JSON object.");
            } else if (model_path.empty() || !ensure_session(model_path, static_cast<int>(context_size))) {
                result = error_json("Could not load the local model file.");
            } else {
                const llama_vocab * vocab = llama_model_get_vocab(g_session.model);
                llama_context * ctx = g_session.ctx;

                common_chat_templates_inputs inputs;
                // Build chat messages/tools directly from our JSON: common_json is a separate
                // wrapper type, so the oaicompat helpers (which take common_json) can't be
                // fed nlohmann::json.
                {
                    const auto & raw_messages = root.at("messages");
                    for (const auto & item : raw_messages) {
                        common_chat_msg msg;
                        msg.role = item.value("role", "user");
                        if (item.contains("content") && item["content"].is_string()) {
                            msg.content = item["content"].get<std::string>();
                        }
                        if (item.contains("tool_call_id") && item["tool_call_id"].is_string()) {
                            msg.tool_call_id = item["tool_call_id"].get<std::string>();
                        }
                        if (item.contains("name") && item["name"].is_string()) {
                            msg.tool_name = item["name"].get<std::string>();
                        }
                        if (item.contains("tool_calls") && item["tool_calls"].is_array()) {
                            for (const auto & raw_call : item["tool_calls"]) {
                                common_chat_tool_call call;
                                call.id = raw_call.value("id", "");
                                const auto fn = raw_call.contains("function")
                                    ? raw_call.at("function")
                                    : nlohmann::json::object();
                                call.name = fn.value("name", "");
                                if (fn.contains("arguments")) {
                                    call.arguments = fn["arguments"].is_string()
                                        ? fn["arguments"].get<std::string>()
                                        : fn["arguments"].dump();
                                }
                                msg.tool_calls.push_back(std::move(call));
                            }
                        }
                        inputs.messages.push_back(std::move(msg));
                    }
                }
                if (root.contains("tools") && root["tools"].is_array()) {
                    for (const auto & item : root["tools"]) {
                        const auto fn = item.contains("function") ? item.at("function") : item;
                        common_chat_tool tool;
                        tool.name = fn.value("name", "");
                        tool.description = fn.value("description", "");
                        tool.parameters = fn.contains("parameters") ? fn["parameters"].dump() : "{}";
                        inputs.tools.push_back(std::move(tool));
                    }
                }
                inputs.tool_choice = COMMON_CHAT_TOOL_CHOICE_AUTO;
                inputs.add_generation_prompt = true;
                inputs.use_jinja = true;
                inputs.parallel_tool_calls = false;
                inputs.enable_thinking = false;

                common_chat_session session(g_session.templates.get(), vocab, inputs, {});
                const std::string prompt = session.prompt().str();
                if (prompt.empty()) {
                    result = error_json("The local model's chat template produced an empty prompt.");
                } else {
                    const int max_tokens = root.contains("maxTokens")
                        ? std::max(1, root.at("maxTokens").get<int>())
                        : 512;
                    const llama_token bos = llama_vocab_bos(vocab);
                    const bool add_special = bos != LLAMA_TOKEN_NULL;
                    const int n_prompt = -llama_tokenize(
                        vocab, prompt.data(), static_cast<int32_t>(prompt.size()), nullptr, 0, add_special, true);
                    std::vector<llama_token> tokens(static_cast<size_t>(std::max(n_prompt, 0)));
                    if (n_prompt <= 0 ||
                        llama_tokenize(vocab, prompt.data(), static_cast<int32_t>(prompt.size()), tokens.data(),
                                       n_prompt, add_special, true) < 0) {
                        result = error_json("Could not tokenize the prompt for the local model.");
                    } else {
                        const int n_ctx = static_cast<int>(llama_n_ctx(ctx));
                        if (n_prompt + 32 >= n_ctx) {
                            result = error_json(
                                "The conversation is too long for this local model's context (" +
                                std::to_string(n_prompt) + " of " + std::to_string(n_ctx) +
                                " tokens). Start a new chat or use a smaller history.");
                        } else {
                            llama_memory_clear(llama_get_memory(ctx), true);
                            llama_batch_ext * batch = llama_batch_ext_init(ctx);
                            const int n_batch = static_cast<int>(llama_n_batch(ctx));
                            bool ok = true;
                            int n_past = 0;
                            for (int i = 0; i < n_prompt; i += n_batch) {
                                const int n = std::min(n_batch, n_prompt - i);
                                const bool last_chunk = i + n == n_prompt;
                                fill_batch(batch, tokens.data() + i, n, i, last_chunk);
                                if (llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, batch) != 0) {
                                    ok = false;
                                    break;
                                }
                                n_past = i + n;
                                if (g_cancel.load()) break;
                            }

                            std::string generated;
                            int n_gen = 0;
                            bool hit_length = false;
                            if (ok && !g_cancel.load()) {
                                const std::string grammar = session.grammar();
                                const std::vector<std::string> stops = session.additional_stops();
                                llama_sampler * smpl =
                                    llama_sampler_chain_init(llama_sampler_chain_default_params());
                                if (!grammar.empty()) {
                                    llama_sampler_chain_add(
                                        smpl, llama_sampler_init_grammar(vocab, grammar.c_str(), "root"));
                                }
                                llama_sampler_chain_add(smpl, llama_sampler_init_greedy());

                                while (n_gen < max_tokens && n_past + 1 <= n_ctx) {
                                    if (g_cancel.load()) break;
                                    const llama_token id = llama_sampler_sample(smpl, g_session.ctx, -1);
                                    if (llama_vocab_is_eog(vocab, id)) break;
                                    char piece[512];
                                    const int len = llama_token_to_piece(vocab, id, piece, sizeof(piece), 0, true);
                                    if (len > 0) generated.append(piece, static_cast<size_t>(len));
                                    ++n_gen;
                                    bool stopped = false;
                                    for (const auto & stop : stops) {
                                        if (!stop.empty() && generated.size() >= stop.size() &&
                                            generated.compare(
                                                generated.size() - stop.size(), stop.size(), stop) == 0) {
                                            generated.resize(generated.size() - stop.size());
                                            stopped = true;
                                            break;
                                        }
                                    }
                                    if (stopped) break;
                                    fill_batch(batch, &id, 1, n_past, true);
                                    if (llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, batch) != 0) {
                                        ok = false;
                                        break;
                                    }
                                    ++n_past;
                                }
                                if (n_gen >= max_tokens || n_past + 1 > n_ctx) hit_length = true;
                                llama_sampler_free(smpl);
                            }
                            llama_batch_ext_free(batch);

                            if (g_cancel.load()) {
                                result = error_json("Local generation was cancelled.");
                            } else if (!ok) {
                                result = error_json("Local inference failed while decoding the prompt.");
                            } else {
                                const common_chat_msg msg =
                                    session.finish(common_chat_input(generated));
                                json message;
                                message["role"] = "assistant";
                                message["content"] = msg.content;
                                if (!msg.tool_calls.empty()) {
                                    message["tool_calls"] = json::array();
                                    int index = 0;
                                    for (const auto & call : msg.tool_calls) {
                                        ++index;
                                        const std::string id = call.id.empty()
                                            ? "call_" + std::to_string(index) + "_" + call.name
                                            : call.id;
                                        message["tool_calls"].push_back({
                                            {"id", id},
                                            {"type", "function"},
                                            {"function",
                                             {{"name", call.name}, {"arguments", call.arguments}}},
                                        });
                                    }
                                }
                                const char * finish_reason = !msg.tool_calls.empty()
                                    ? "tool_calls"
                                    : (hit_length ? "length" : "stop");
                                json out;
                                out["choices"] = json::array({
                                    {{"index", 0}, {"message", message}, {"finish_reason", finish_reason}},
                                });
                                out["usage"] = {
                                    {"prompt_tokens", n_prompt},
                                    {"completion_tokens", n_gen},
                                    {"total_tokens", n_prompt + n_gen},
                                };
                                result = out.dump();
                            }
                        }
                    }
                }
            }
        } catch (const std::exception & e) {
            result = error_json(std::string("Local inference error: ") + e.what());
        } catch (...) {
            result = error_json("Local inference failed with an unknown error.");
        }
    }
    return env->NewStringUTF(result.c_str());
}

JNIEXPORT void JNICALL
Java_com_ezfinance_app_data_munim_LlamaCppLocalEngine_nativeCancel(JNIEnv *, jobject /*thiz*/) {
    g_cancel.store(true);
}

JNIEXPORT void JNICALL
Java_com_ezfinance_app_data_munim_LlamaCppLocalEngine_nativeClose(JNIEnv *, jobject /*thiz*/) {
    g_cancel.store(true);
    std::lock_guard<std::mutex> lock(g_mutex);
    free_session();
}

} // extern "C"
