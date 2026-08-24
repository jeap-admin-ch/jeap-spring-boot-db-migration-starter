package ch.admin.bit.jeap.starter.db.rhos.it;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Minimal TCP forwarder that stands in for the platform's PostgreSQL service endpoint
 * (Kubernetes service / operator-managed routing to the current primary).
 * <p>
 * {@link #routeTo(String, int)} only affects <em>new</em> client connections. Connections that are
 * already established keep talking to the node they were opened against - exactly what a pooled
 * JDBC connection does while the endpoint is re-pointed after a failover.
 */
final class SwitchableTcpProxy implements AutoCloseable {

    private final ServerSocket serverSocket;
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private volatile InetSocketAddress target;

    SwitchableTcpProxy(String targetHost, int targetPort) throws IOException {
        this.serverSocket = new ServerSocket(0);
        this.target = new InetSocketAddress(targetHost, targetPort);
        Thread.ofPlatform().daemon().name("switchable-proxy-acceptor").start(this::acceptLoop);
    }

    int getPort() {
        return serverSocket.getLocalPort();
    }

    void routeTo(String host, int port) {
        this.target = new InetSocketAddress(host, port);
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket client = serverSocket.accept();
                Socket upstream = new Socket(target.getHostString(), target.getPort());
                sockets.add(client);
                sockets.add(upstream);
                pipe(client, upstream);
                pipe(upstream, client);
            } catch (IOException e) {
                // proxy closed or upstream unreachable: drop the connection attempt
            }
        }
    }

    private void pipe(Socket from, Socket to) {
        Thread.ofPlatform().daemon().start(() -> {
            try (InputStream in = from.getInputStream(); OutputStream out = to.getOutputStream()) {
                in.transferTo(out);
            } catch (IOException e) {
                // peer closed
            } finally {
                closeQuietly(from);
                closeQuietly(to);
            }
        });
    }

    @Override
    public void close() {
        closeQuietly(serverSocket);
        sockets.forEach(SwitchableTcpProxy::closeQuietly);
    }

    private static void closeQuietly(AutoCloseable closeable) {
        try {
            closeable.close();
        } catch (Exception ignored) {
            // best effort
        }
    }
}
