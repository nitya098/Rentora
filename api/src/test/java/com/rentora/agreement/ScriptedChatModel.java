package com.rentora.agreement;

import com.rentora.ai.ChatModel;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/** A stand-in AI model whose replies a test decides. Records the prompts it was sent. */
public class ScriptedChatModel implements ChatModel {

    public final List<String> prompts = new ArrayList<>();
    private final BiFunction<String, String, String> replies;

    public ScriptedChatModel(BiFunction<String, String, String> replies) {
        this.replies = replies;
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public String model() {
        return "scripted";
    }

    @Override
    public String providerName() {
        return "Test AI";
    }

    @Override
    public ChatReply complete(String system, String user) {
        prompts.add(user);
        return new ChatReply(replies.apply(system, user), "scripted-1", 100, 50, 5);
    }
}
