package com.acompanhaai.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Limit LOGIN = new Limit(10, Duration.ofMinutes(15));
    private static final Limit REGISTER = new Limit(8, Duration.ofHours(1));
    private static final Limit REFRESH = new Limit(30, Duration.ofMinutes(15));
    private static final Limit PRODUCT = new Limit(60, Duration.ofMinutes(1));
    private static final Limit PRICE = new Limit(120, Duration.ofMinutes(1));

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }
        Limit limit = limitFor(request);
        if (limit != null && !allow(request.getRemoteAddr() + " " + limit.name, limit)) {
            response.setStatus(429);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"message\":\"Muitas tentativas. Espere um pouco e tente de novo.\",\"fields\":{}}");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static Limit limitFor(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if (HttpMethod.POST.matches(method) && path.endsWith("/api/auth/login")) {
            return LOGIN;
        }
        if (HttpMethod.POST.matches(method) && path.endsWith("/api/auth/register")) {
            return REGISTER;
        }
        if (HttpMethod.POST.matches(method) && path.endsWith("/api/auth/refresh")) {
            return REFRESH;
        }
        if (HttpMethod.GET.matches(method) && path.startsWith("/api/products")) {
            return PRODUCT;
        }
        if (HttpMethod.POST.matches(method) && path.contains("/items")) {
            return PRICE;
        }
        return null;
    }

    private boolean allow(String key, Limit limit) {
        long now = System.currentTimeMillis();
        long oldest = now - limit.window.toMillis();
        Deque<Long> window = hits.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && window.peekFirst() < oldest) {
                window.removeFirst();
            }
            if (window.size() >= limit.max) {
                return false;
            }
            window.addLast(now);
            return true;
        }
    }

    private record Limit(int max, Duration window, String name) {
        private Limit(int max, Duration window) {
            this(max, window, max + "/" + window.toSeconds());
        }
    }
}
