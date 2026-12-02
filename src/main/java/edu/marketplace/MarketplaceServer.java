package edu.marketplace;

import edu.marketplace.config.DatabaseInitializer;
import edu.marketplace.web.AssetsServlet;
import edu.marketplace.web.MarketplaceServlet;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;

import java.nio.file.Files;
import java.nio.file.Path;

public final class MarketplaceServer {
    private MarketplaceServer() {}

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        var newDemoCredentials = DatabaseInitializer.initialize();

        Path base = Path.of("target", "embedded-tomcat").toAbsolutePath();
        Files.createDirectories(base);
        Tomcat tomcat = new Tomcat();
        tomcat.setBaseDir(base.toString());
        tomcat.setPort(port);
        tomcat.getConnector();

        Context context = tomcat.addContext("", base.toString());
        context.setSessionTimeout(30);
        Tomcat.addServlet(context, "marketplace", new MarketplaceServlet());
        context.addServletMappingDecoded("/*", "marketplace");
        Tomcat.addServlet(context, "assets", new AssetsServlet());
        context.addServletMappingDecoded("/assets/*", "assets");

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { tomcat.stop(); tomcat.destroy(); } catch (Exception ignored) { }
        }, "marketplace-shutdown"));
        tomcat.start();
        System.out.println("Online Marketplace is running at http://localhost:" + port);
        if (!newDemoCredentials.isEmpty()) {
            System.out.println("New demo account credentials (shown only on first creation; keep private):");
            newDemoCredentials.forEach(System.out::println);
        }
        tomcat.getServer().await();
    }
}
