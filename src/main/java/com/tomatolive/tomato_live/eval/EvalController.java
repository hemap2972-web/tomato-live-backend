package com.tomatolive.tomato_live.eval;

import com.tomatolive.tomato_live.auth.JwtService;
import com.tomatolive.tomato_live.auth.Role;
import com.tomatolive.tomato_live.auth.User;
import com.tomatolive.tomato_live.auth.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/eval")
public class EvalController {

    @Value("${app.eval.enabled:false}")
    private boolean evalEnabled;

    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final StringRedisTemplate redisTemplate;

    public EvalController(UserRepository userRepository, JwtService jwtService, StringRedisTemplate redisTemplate) {
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.redisTemplate = redisTemplate;
    }

    public record Near(double lat, double lng) {}
    public record EvalRequest(int riders, int restaurants, int customers, Near near, Integer rider_capacity) {}
    public record ActorDto(String id, String token, Integer capacity) {}
    public record EvalResponse(List<ActorDto> riders, List<ActorDto> restaurants, List<ActorDto> customers) {}

    @PostMapping("/actors")
    public EvalResponse seedActors(@RequestBody EvalRequest req) {
        if (!evalEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Eval endpoint disabled");
        }

        int capacity = req.rider_capacity() != null ? req.rider_capacity() : 2;
        double baseLat = req.near() != null ? req.near().lat() : 12.9716;
        double baseLng = req.near() != null ? req.near().lng() : 77.5946;

        List<ActorDto> riders = new ArrayList<>();
        for (int i = 0; i < req.riders(); i++) {
            double lat = baseLat + (i * 0.0005);
            double lng = baseLng + (i * 0.0005);
            User u = userRepository.save(new User(UUID.randomUUID().toString(), Role.RIDER, lat, lng, capacity));
            redisTemplate.opsForGeo().add("riders:geo", new Point(lng, lat), u.getId());
            redisTemplate.opsForValue().set("rider:online:" + u.getId(), "1", Duration.ofSeconds(60));
            riders.add(new ActorDto(u.getId(), jwtService.generateToken(u), capacity));
        }

        List<ActorDto> restaurants = new ArrayList<>();
        for (int i = 0; i < req.restaurants(); i++) {
            User u = userRepository.save(new User(UUID.randomUUID().toString(), Role.RESTAURANT, baseLat, baseLng, 0));
            restaurants.add(new ActorDto(u.getId(), jwtService.generateToken(u), null));
        }

        List<ActorDto> customers = new ArrayList<>();
        for (int i = 0; i < req.customers(); i++) {
            User u = userRepository.save(new User(UUID.randomUUID().toString(), Role.CUSTOMER, baseLat, baseLng, 0));
            customers.add(new ActorDto(u.getId(), jwtService.generateToken(u), null));
        }

        return new EvalResponse(riders, restaurants, customers);
    }
}
