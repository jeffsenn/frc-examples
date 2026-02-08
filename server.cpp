#include <iostream>
#include <vector>
#include <string>
#include <cstring>
#include <unistd.h>
#include <fcntl.h>
#include <sys/select.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <chrono>
#include <algorithm>

#define PORT 5802

// Utility to set socket to non-blocking mode
void set_nonblocking(int sock) {
    int opts = fcntl(sock, F_GETFL);
    if (opts >= 0) {
        fcntl(sock, F_SETFL, opts | O_NONBLOCK);
    }
}

int main() {
    int listen_sock = socket(AF_INET, SOCK_STREAM, 0);
    
    int opt = 1;
    setsockopt(listen_sock, SOL_SOCKET, SO_REUSEADDR, &opt, sizeof(opt));
    
    set_nonblocking(listen_sock);

    sockaddr_in addr;
    memset(&addr, 0, sizeof(addr));
    addr.sin_family = AF_INET;
    addr.sin_addr.s_addr = INADDR_ANY;
    addr.sin_port = htons(PORT);

    if (bind(listen_sock, (struct sockaddr*)&addr, sizeof(addr)) < 0) {
        perror("Bind failed");
        return 1;
    }
    
    listen(listen_sock, 5);

    std::vector<int> clients;
    auto last_send_time = std::chrono::steady_clock::now();

    std::cout << "Server listening on port " << PORT << " (using select)..." << std::endl;

    while (true) {
        fd_set readfds;
        FD_ZERO(&readfds);
        FD_SET(listen_sock, &readfds);
        
        int max_fd = listen_sock;
        for (int fd : clients) {
            FD_SET(fd, &readfds);
            if (fd > max_fd) max_fd = fd;
        }
        struct timeval tv;
        tv.tv_sec = 0;
        tv.tv_usec = 10000; 

        int activity = select(max_fd + 1, &readfds, NULL, NULL, &tv);

        // Handle new incoming connections
        if (activity > 0 && FD_ISSET(listen_sock, &readfds)) {
            int conn_sock = accept(listen_sock, NULL, NULL);
            if (conn_sock >= 0) {
                set_nonblocking(conn_sock);
                clients.push_back(conn_sock);
                std::cout << "Client " << conn_sock << " joined the party." << std::endl;
            }
        }
        for (auto it = clients.begin(); it != clients.end(); ) {
            if (FD_ISSET(*it, &readfds)) {
                char buffer[1024];
                ssize_t n = recv(*it, buffer, sizeof(buffer), 0);
                if (n <= 0) { 
                    if (n == 0 || (errno != EAGAIN && errno != EWOULDBLOCK)) {
                        std::cout << "Client " << *it << " disconnected via recv." << std::endl;
                        close(*it);
                        it = clients.erase(it);
                        continue; 
                    }
                } else {
                  std::cout << "Received " << n << " bytes from " << *it << std::endl;
                }
            }
            ++it;
        }        

        // Periodic Task: Write to all clients every 2 seconds
        auto now = std::chrono::steady_clock::now();
        if (std::chrono::duration_cast<std::chrono::seconds>(now - last_send_time).count() >= 2) {
              auto now_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
                        std::chrono::system_clock::now().time_since_epoch()
                                                                                  ).count();
              std::string msg = "Hello from C++ [" + std::to_string(now_ms) + " ms]\n";
            
            for (auto it = clients.begin(); it != clients.end(); ) {
                ssize_t n = send(*it, msg.c_str(), msg.length(), 0);
                
                if (n < 0) {
                    // If the error isn't "would block", the client likely disconnected
                    if (errno != EAGAIN && errno != EWOULDBLOCK) {
                        std::cout << "Client " << *it << " disconnected." << std::endl;
                        close(*it);
                        it = clients.erase(it);
                        continue;
                    }
                }
                ++it;
            }
            last_send_time = now;
        }
    }

    close(listen_sock);
    return 0;
}
