# Android public-SDK event gateway
- `PostlainAndroidEventGateway.java`: opt-in, host-owned Android ComponentCallbacks2 and PowerManager thermal listeners; calls host-provided Sink for fresh environment and lifecycle events. Registration and disposal explicit, no polling thread, service, hidden permission, direct native pointer ownership or global singleton.
