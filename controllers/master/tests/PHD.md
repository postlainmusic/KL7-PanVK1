# Master tests map

- `controller_test.c`: C-side integration and failure-mode tests, linked against postlain_controller and real postlain_foundation. Checks deterministic lifecycle order and reverse cleanup. No mock APK, OS adapter or device.
