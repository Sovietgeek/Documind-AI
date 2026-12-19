package com.documind.knowledge;

import com.documind.config.ChatProperties;
import jakarta.annotation.PreDestroy;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.*;

@Component
class ProjectModel {
    private final ObjectProvider<ChatModel> models;
    private final ChatProperties settings;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Semaphore capacity = new Semaphore(2);

    ProjectModel(ObjectProvider<ChatModel> models, ChatProperties settings) {
        this.models = models;
        this.settings = settings;
    }

    Optional<String> generate(String instruction, String input) {
        var model = models.getIfAvailable();
        if (model == null) return Optional.empty();
        return bounded(() -> ChatClient.builder(model).build().prompt()
                .system(instruction).user(input)
                .options(ChatOptions.builder().maxTokens(Math.min(240, settings.maxOutputTokens())))
                .call().content()).map(String::strip);
    }

    <T> Optional<T> bounded(Callable<T> work) {
        Future<T> future = executor.submit(() -> {
            if (!capacity.tryAcquire()) return null;
            try {
                return work.call();
            } finally {
                capacity.release();
            }
        });
        try {
            return Optional.ofNullable(future.get(settings.requestTimeout().toMillis(), TimeUnit.MILLISECONDS));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            future.cancel(true);
        } catch (ExecutionException | TimeoutException unavailable) {
            future.cancel(true);
        }
        return Optional.empty();
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
