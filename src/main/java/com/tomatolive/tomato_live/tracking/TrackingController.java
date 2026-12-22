package com.tomatolive.tomato_live.tracking;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@RestController
@RequestMapping("/api/orders")
public class TrackingController {

    private final Map<String, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

    @GetMapping(value = "/{id}/track", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter trackOrder(@PathVariable String id) {
        SseEmitter emitter = new SseEmitter(0L);
        emitters.computeIfAbsent(id, k -> new CopyOnWriteArrayList<>()).add(emitter);

        emitter.onCompletion(() -> removeEmitter(id, emitter));
        emitter.onTimeout(() -> removeEmitter(id, emitter));
        emitter.onError(e -> removeEmitter(id, emitter));

        try {
            emitter.send(SseEmitter.event().name("connected").data(Map.of("order_id", id, "status", "STREAMING")));
        } catch (IOException ignored) {}

        return emitter;
    }

    public void broadcastUpdate(String orderId, Map<String, Object> payload) {
        List<SseEmitter> list = emitters.get(orderId);
        if (list == null) return;
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event().name("update").data(payload));
            } catch (IOException e) {
                removeEmitter(orderId, emitter);
            }
        }
    }

    private void removeEmitter(String orderId, SseEmitter emitter) {
        List<SseEmitter> list = emitters.get(orderId);
        if (list != null) list.remove(emitter);
    }
}
