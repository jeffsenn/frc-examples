import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.*;

public class Server {
    private static final int PORT = 5801;
    private static final Set<SocketChannel> clients = Collections.newSetFromMap(new ConcurrentHashMap<>());

    public static void main(String[] args) throws IOException {
        Selector selector = Selector.open();
        ServerSocketChannel serverChannel = ServerSocketChannel.open();
        serverChannel.bind(new InetSocketAddress(PORT));
        serverChannel.configureBlocking(false); // Set to non-blocking
        serverChannel.register(selector, SelectionKey.OP_ACCEPT);
        System.out.println("Server started on port " + PORT);
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleAtFixedRate(() -> broadcast(), 10, 10, TimeUnit.SECONDS);
        while (true) {
            selector.select();
            Set<SelectionKey> selectedKeys = selector.selectedKeys();
            Iterator<SelectionKey> iter = selectedKeys.iterator();
            while (iter.hasNext()) {
                SelectionKey key = iter.next();
                if (key.isAcceptable()) {
                    registerClient(serverChannel, selector);
                }
                iter.remove();
            }
        }
    }

    private static void registerClient(ServerSocketChannel serverChannel, Selector selector) throws IOException {
        SocketChannel client = serverChannel.accept();
        client.configureBlocking(false);
        client.register(selector, SelectionKey.OP_READ);
        clients.add(client);
        System.out.println("New client connected: " + client.getRemoteAddress());
    }

    private static void broadcast() {
        //the actual data would be formatted here:
        String msg = "Hello at: " + System.currentTimeMillis() + "\n";
        ByteBuffer buffer = ByteBuffer.wrap(msg.getBytes());
        for (SocketChannel client : clients) {
            try {
                if (client.isOpen()) {
                    client.write(buffer);
                    buffer.rewind();
                }
            } catch (IOException e) {
                System.out.println("Removing disconnected client.");
                clients.remove(client);
            }
        }
    }
}
