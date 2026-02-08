

@Override
public void robotInit() {
    //poll the data mode:
    MultiConnectionManager manager = new MultiConnectionManager(null);
    manager.addConnection("VisionPi1", "10.10.10.10", 5800);
    manager.addConnection("VisionPi2", "10.10.10.11", 5800);
    //...
    manager.start();

    //or callback for more event driven
    //MultiConnectionManager manager = new MultiConnectionManager(callback); //see TestClient.java
}

@Override
public void teleopPeriodic() {
    // Access data by name from any thread safely
    String visionData = MultiConnectionManager.globalDataStore.getOrDefault("VisionPi", "No Data");
}
