
package com.AccioJob.krikBuzz.live;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RedisNetworkDiagnostics implements ApplicationRunner {

    private static final Logger log =
            LoggerFactory.getLogger(RedisNetworkDiagnostics.class);

    private final Environment environment;
    private final StringRedisTemplate redis;

    public RedisNetworkDiagnostics(
            Environment environment,
            StringRedisTemplate redis) {

        this.environment = environment;
        this.redis = redis;
    }

    @Override
    @Order(1)
    public void run(ApplicationArguments args) {

        log.info("==============================================");
        log.info("       REDIS NETWORK DIAGNOSTICS START       ");
        log.info("==============================================");

        String redisUrl = environment.getProperty(
                "spring.data.redis.url"
        );

        String host;
        int port;

        try {

            if (redisUrl != null && !redisUrl.isBlank()) {

                URI uri = URI.create(redisUrl);

                host = uri.getHost();
                port = uri.getPort() == -1 ? 6379 : uri.getPort();

                log.info("Redis URL detected.");
                log.info("Redis scheme: {}", uri.getScheme());

            } else {

                host = environment.getProperty(
                        "spring.data.redis.host",
                        "localhost"
                );

                port = environment.getProperty(
                        "spring.data.redis.port",
                        Integer.class,
                        6379
                );
            }

            log.info("Redis hostname: {}", host);
            log.info("Redis port: {}", port);

            if (host == null || host.isBlank()) {
                throw new IllegalStateException(
                        "Redis hostname is missing"
                );
            }

        } catch (Exception e) {

            log.error("FAILED TO READ REDIS CONFIGURATION", e);
            return;
        }

        // STEP 1: DNS RESOLUTION

        log.info("========== STEP 1: DNS RESOLUTION ==========");

        try {

            InetAddress[] addresses =
                    InetAddress.getAllByName(host);

            log.info("DNS RESOLUTION SUCCESSFUL");
            log.info("Resolved IP count: {}", addresses.length);

            for (InetAddress address : addresses) {
                log.info("Resolved IP: {}", address.getHostAddress());
            }

        } catch (Exception e) {

            log.error("DNS RESOLUTION FAILED");
            log.error("Exception: ", e);
            return;
        }

        // STEP 2: TCP CONNECTIVITY

        log.info("========== STEP 2: TCP CONNECTIVITY ==========");

        try (Socket socket = new Socket()) {

            long start = System.currentTimeMillis();

            socket.connect(
                    new InetSocketAddress(host, port),
                    5000
            );

            long duration =
                    System.currentTimeMillis() - start;

            log.info("TCP CONNECTION SUCCESSFUL");
            log.info("Remote address: {}", socket.getRemoteSocketAddress());
            log.info("Connection duration: {} ms", duration);

        } catch (Exception e) {

            log.error("TCP CONNECTION FAILED");
            log.error("Exception type: {}", e.getClass().getName());
            log.error("Exception message: {}", e.getMessage());
            log.error("Full exception:", e);
            return;
        }

        // STEP 3: REDIS AUTHENTICATION + TLS + PING

        log.info("========== STEP 3: REDIS PING ==========");

        try {

            long start = System.currentTimeMillis();

            String response = redis.getConnectionFactory()
                    .getConnection()
                    .ping();

            long duration =
                    System.currentTimeMillis() - start;

            log.info("REDIS PING SUCCESSFUL");
            log.info("Redis response: {}", response);
            log.info("Redis connection duration: {} ms", duration);

        } catch (Exception e) {

            log.error("REDIS PING FAILED");
            log.error("Exception type: {}", e.getClass().getName());
            log.error("Exception message: {}", e.getMessage());
            log.error("Full exception:", e);
        }

        log.info("==============================================");
        log.info("        REDIS NETWORK DIAGNOSTICS END        ");
        log.info("==============================================");
    }
}
