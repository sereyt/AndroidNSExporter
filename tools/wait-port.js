#!/usr/bin/env node
// Wait until a local TCP port accepts connections (CI readiness check).
const net = require('net');
const port = Number(process.argv[2] || 18080);
const deadline = Date.now() + 10000;
function probe() {
    const socket = net.connect(port, '127.0.0.1');
    socket.on('connect', () => {
        socket.destroy();
        process.exit(0);
    });
    socket.on('error', () => {
        socket.destroy();
        if (Date.now() >= deadline) {
            console.error('port ' + port + ' is not ready');
            process.exit(1);
        }
        setTimeout(probe, 150);
    });
}
probe();
