// attach <port on 127.0.0.1> <hub port> <speed>: connects to UsbCamera and hands the connection to the kernel as a USB cable.
// Runs inside the emulated phone, as root. Build on the computer: gcc -static -O2 -o attach attach.c   (x86_64 images)
// hub port 0, speed 3 = High Speed; hub port 8, speed 5 = SuperSpeed (numbers of the kernel's enum usb_device_speed)
#include <arpa/inet.h>
#include <errno.h>
#include <fcntl.h>
#include <netinet/tcp.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <unistd.h>

int main(int count, char **args) {
    if (count < 4) { puts("attach <port> <hub port> <speed>"); return 2; }
    struct sockaddr_in to = {.sin_family = AF_INET, .sin_port = htons(atoi(args[1])), .sin_addr.s_addr = htonl(INADDR_LOOPBACK)};
    int s = socket(AF_INET, SOCK_STREAM, 0), on = 1;
    if (connect(s, (void *)&to, sizeof to)) { printf("computer: %s\n", strerror(errno)); return 1; }
    setsockopt(s, IPPROTO_TCP, TCP_NODELAY, &on, sizeof on);

    char line[80];
    int length = snprintf(line, sizeof line, "%s %d 65538 %s", args[2], s, args[3]);
    int port = open("/sys/devices/platform/vhci_hcd.0/attach", O_WRONLY);
    if (port < 0 || write(port, line, length) != length) { printf("cable: %s\n", strerror(errno)); return 1; }
    printf("cable in (hub port %s)\n", args[2]);
    return 0;
}
