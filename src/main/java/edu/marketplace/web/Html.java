package edu.marketplace.web;

import edu.marketplace.domain.Role;
import edu.marketplace.domain.UserAccount;
import jakarta.servlet.http.HttpSession;

import java.util.UUID;

final class Html {
    private Html() {}

    static String escape(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    static String csrfToken(HttpSession session) {
        Object token = session.getAttribute("csrf");
        if (token == null) {
            token = UUID.randomUUID().toString();
            session.setAttribute("csrf", token);
        }
        return token.toString();
    }

    static String csrfInput(HttpSession session) {
        return "<input type='hidden' name='_csrf' value='" + escape(csrfToken(session)) + "'>";
    }

    static String page(String title, UserAccount user, String content, HttpSession session) {
        StringBuilder nav = new StringBuilder("<a href='/'>Shop</a>");
        if (user == null) {
            nav.append("<a href='/login'>Sign in</a><a class='nav-cta' href='/register'>Create account</a>");
        } else {
            nav.append("<span class='nav-user'>Hi, ").append(escape(user.name())).append("</span>");
            if (user.role() == Role.BUYER) {
                nav.append("<a href='/cart'>Cart</a><a href='/orders'>Orders</a><a href='/wishlist'>Wishlist</a><a href='/account'>Account</a>");
            } else if (user.role() == Role.SELLER) {
                nav.append("<a href='/seller'>Seller dashboard</a>");
            } else {
                nav.append("<a href='/admin'>Admin dashboard</a>");
            }
            nav.append("<form class='nav-logout' method='post' action='/logout'>")
                    .append(csrfInput(session)).append("<button class='nav-link' type='submit'>Sign out</button></form>");
        }
        String flash = "";
        Object message = session.getAttribute("flash");
        if (message != null) {
            flash = "<div class='flash' role='status'>" + escape(message.toString()) + "</div>";
            session.removeAttribute("flash");
        }
        return "<!doctype html><html lang='en'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width, initial-scale=1'>"
                + "<title>" + escape(title) + " · Marketly</title>"
                + "<link rel='stylesheet' href='/assets/app.css'></head><body>"
                + "<header class='site-header'><a class='brand' href='/'><span class='brand-mark'>m</span>marketly</a>"
                + "<nav>" + nav + "</nav></header><main class='container'>" + flash + content
                + "</main><footer class='site-footer'>Marketly · Java JDBC marketplace demo</footer></body></html>";
    }

    static String input(String label, String name, String type, String value, boolean required) {
        return "<label class='field'><span>" + escape(label) + "</span><input name='" + escape(name)
                + "' type='" + escape(type) + "' value='" + escape(value) + "'"
                + (required ? " required" : "") + "></label>";
    }

    static String textarea(String label, String name, String value, boolean required) {
        return "<label class='field'><span>" + escape(label) + "</span><textarea name='" + escape(name)
                + "' rows='3'" + (required ? " required" : "") + ">" + escape(value) + "</textarea></label>";
    }

    static String button(String text, String cssClass) {
        return "<button class='" + escape(cssClass) + "' type='submit'>" + escape(text) + "</button>";
    }
}
