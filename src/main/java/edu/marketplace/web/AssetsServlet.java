package edu.marketplace.web;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.InputStream;

public class AssetsServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (!"/app.css".equals(request.getPathInfo())) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        response.setContentType("text/css; charset=UTF-8");
        response.setHeader("Cache-Control", "public, max-age=3600");
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream("static/app.css")) {
            if (stream == null) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            stream.transferTo(response.getOutputStream());
        }
    }
}
