# Zen Garden Controller

Minimal Android controller for one A4988 stepper motor through the ESP32 Wi-Fi access point.

1. Connect the phone to `ZenGarden-ESP32` (password: `Garden123`). If Android warns that the network has no internet, stay connected.
2. Open the app and tap **اتصال به ESP32**.
3. Start with 100 steps, speed 100, acceleration 100.
4. Choose left or right and tap **اجرای حرکت**.

WebSocket: `ws://192.168.4.1:80/ws`

Commands: `motion.test`, `motion.stop`.

Network stop is not a hardware emergency stop. Keep a physical power cutoff available and test unloaded.

Every push to main runs GitHub Actions. Download artifact `zen-garden-controller-debug-apk` from the successful workflow run.
