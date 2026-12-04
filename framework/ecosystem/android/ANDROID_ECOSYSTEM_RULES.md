# Android Ecosystem rules

Native Google flow requires approved Google OAuth client, real POSTLAIN backend verification over TLS and host-owned session management. No local JWT trust, embedded client secret, WebView credential interception, silent notification or APK install. Never silently request permission or claim production login before actual app connection and backend evidence.
