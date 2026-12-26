package com.rakshit.payflow.infra;
import jakarta.servlet.FilterChain; import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest; import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException; import java.nio.charset.StandardCharsets; import java.security.MessageDigest;
@Component
public class ApiKeyFilter extends OncePerRequestFilter {
    private final String apiKey;
    public ApiKeyFilter(@Value("${payflow.api-key}") String apiKey) { this.apiKey = apiKey; }
    @Override protected boolean shouldNotFilter(HttpServletRequest req) {
        return req.getRequestURI().startsWith("/actuator/health");
    }
    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String provided = req.getHeader("X-Api-Key");
        boolean ok = provided != null && MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8), apiKey.getBytes(StandardCharsets.UTF_8));
        if (!ok) { res.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Missing or invalid X-Api-Key"); return; }
        chain.doFilter(req, res);
    }
}
