# frc-examples

Some example code of a very simple asynchronous TCP implementation.

server (would run on vision/data/sensor and allow connections from robot to get data)
  -- C++ version: server.cpp
  -- Java (could use for testing): Server.java
  
client (would run in the robot and make connections to all the servers it needed data from)
  -- Java class: MultiConnectionManager
     Java test: TestClient.java (for local laptop test)
     See robot.java for how might use in robot.

The idea here is:
  -- very simple TCP (native features / no external libraries)
  -- no protocol buffers
  -- simple "one line of text" (could be formatted... eg "10.2, 1443.2, no position, blah blah...")
  -- asynchronous, so no blocking, high performance
  -- robust to disconnect/re-connect with little "cleanup or other error handling"


g++ -o server server.cpp

./server &

java TestClient.java &

java Server.java &

