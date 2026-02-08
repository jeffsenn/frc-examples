import java.util.HashMap;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;

public class TestClient {

    public static class Callback implements AsyncMultiManager.MyEventCallback {
        @Override
        public void myEvent(String name, String data) {
            System.out.printf("EVENT [%s]: %s%n", name, data);
        }
    }
    
    public static void main(String[] args) {
        AsyncMultiManager manager = new AsyncMultiManager(new Callback());
        manager.addConnection("VisionPi1", "localhost", 5801);
        manager.addConnection("VisionPi2", "localhost", 5802);        
        //manager.addConnection("VisionPi2", "10.10.10.11", 5800);
        //...
        System.out.println("Starting Async Network Manager...");
        manager.start();
        
        Timer reportTimer = new Timer();
        reportTimer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                System.out.println("\n--- Global Data Store Report ---");
                if (manager.dataStore.isEmpty()) {
                    System.out.println("No data received yet (Check connections).");
                } else {
                    manager.dataStore.forEach((name, data) -> {
                        System.out.printf("[%s]: %s %d %n", name, data.data(), data.time());
                    });
                }
                System.out.println("--------------------------------\n");
            }
        }, 0, 30000); // Start immediately, repeat every 30,000ms

        try {
            System.out.println("Test running. Press Ctrl+C to stop.");
            Thread.sleep(Long.MAX_VALUE);
        } catch (InterruptedException e) {
            System.out.println("Test interrupted.");
        }
    }
}
