import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.ConcurrentHashMap;

public class AsyncMultiManager implements Runnable {
    public interface MyEventCallback {
        void myEvent(String name, String data);
    }    
    public record DataRecord(String data, long time)  {
        public DataRecord(String data) {
            this(data, System.currentTimeMillis());
        }
    }
    public static class ConnectionState {
        final String name;
        final String addr;
        final int port;
        public int connected = 0;
        protected StringBuilder buffer = new StringBuilder(); 
        protected SocketChannel channel;
        protected long lastAttempt = 0;
        ConnectionState(String name, String addr, int port) {
            this.name = name;
            this.addr = addr;            
            this.port = port;
        }
    }
    public final ConcurrentHashMap<String, DataRecord> dataStore = new ConcurrentHashMap<>();
    private final Map<String, ConnectionState> targets = new ConcurrentHashMap<>();
    private final MyEventCallback cb;
    private Selector selector;
    private Thread thread;
    private volatile boolean stop = false;
    
    public AsyncMultiManager(MyEventCallback cb) {
        this.cb = cb;
    }
    
    public void addConnection(String name, String addr, int port) {
        this.targets.put(name, new ConnectionState(name, addr, port));        
    }
    
    public void start() {
        thread = new Thread(this, "AsycnMultiManagerThread");
        thread.setDaemon(true); //exit this if main exits
        thread.start();
    }
    
    public void stop() {
        stop = true;
        if(selector != null) {
            selector.wakeup();
        }
    }
    

    @Override
    public void run() {
        try {
            selector = Selector.open();
            while (!Thread.currentThread().isInterrupted() && !stop) {
                checkRetries(); //make connections
                
                // Select with a short timeout to keep the retry loop spinning
                // this will also affect retry frequency
                if (selector.select(1000) == 0) continue;

                Iterator<SelectionKey> keys = selector.selectedKeys().iterator();
                while (keys.hasNext()) {
                    SelectionKey key = keys.next();
                    keys.remove();
                    if (!key.isValid()) continue;
                    try {
                        if (key.isConnectable()) {
                            handleConnect(key);
                        } else if (key.isReadable()) {
                            handleRead(key);
                        }
                    } catch (IOException e) {
                        System.err.println("Failure: " + e.getMessage());
                        handleFailure(key);
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Critical Selector Failure: " + e.getMessage());
        } finally {
            try {
                for (ConnectionState state : targets.values()) {
                    if (state.channel != null) state.channel.close();
                }
                if (selector != null) selector.close();
            } catch (IOException e) {
            }
        }
    }

    private void checkRetries() {
        for (ConnectionState state : targets.values()) {
            if(state.connected == 0) {
                initiateConnection(state);
            }
        }
    }

    private void initiateConnection(ConnectionState state) {
        long now = System.currentTimeMillis();
        if(now - state.lastAttempt < 1000) return; //only attempt every second
        state.lastAttempt = now;
        try {
            SocketChannel channel = SocketChannel.open();
            channel.configureBlocking(false);
            channel.connect(new InetSocketAddress(state.addr, state.port));
            channel.register(selector, SelectionKey.OP_CONNECT, state);
            state.connected = 1; //connecting...
            state.channel = channel;
        } catch (IOException e) {
            System.err.println("Failed to initiate " + state.name + ": " + e.getMessage());
            state.connected = 0;
        }
    }

    private void handleConnect(SelectionKey key) throws IOException {
        SocketChannel channel = (SocketChannel) key.channel();
        ConnectionState state = (ConnectionState) key.attachment();
        try {
            if (channel.finishConnect()) {
                state.connected = 2; //connected
                channel.register(selector, SelectionKey.OP_READ, state);
            }
        } catch (IOException e) {
                System.err.println("Failure: " + e.getMessage());            
                handleFailure(key);
        }
    }
    
    private void handleRead(SelectionKey key) throws IOException {
        SocketChannel channel = (SocketChannel) key.channel();
        ConnectionState state = (ConnectionState) key.attachment();
        ByteBuffer byteBuffer = ByteBuffer.allocate(1024);

        int bytesRead = channel.read(byteBuffer);
        if (bytesRead == -1) throw new IOException("Stream closed");

        byteBuffer.flip();
        state.buffer.append(StandardCharsets.UTF_8.decode(byteBuffer));
        
        int newlineIndex;
        //this just parses for a single line - but you could add more complex stuff here
        while ((newlineIndex = state.buffer.indexOf("\n")) != -1) {
            String line = state.buffer.substring(0, newlineIndex).trim();
            state.buffer.delete(0, newlineIndex + 1);
            dataStore.put(state.name, new DataRecord(line));
            if(cb != null) cb.myEvent(state.name, line);
            //could also notify the main thread here if want to be event driven
        }
    }

    private void handleFailure(SelectionKey key) {
        ConnectionState state = (ConnectionState) key.attachment();
        if (state != null) {
            state.connected = 0;
            state.buffer.setLength(0);
            System.out.println("Connection lost to " + state.name + "(" + state.addr + "). Will retry...");
        }
        try {
            if(key.channel() != null) key.channel().close();
        } catch (IOException ignored) {}
        key.cancel();
    }
}
