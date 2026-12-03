# Identity policy map
- `postlain_identity.h`: portable C99 contract.
- `src/identity.cpp`: strict signed envelope policy evaluator.
- `tests/identity_test.c`: host C integration tests, test-only fake signature callback.
- `CMakeLists.txt`: C++20 static target plus host CTest.
