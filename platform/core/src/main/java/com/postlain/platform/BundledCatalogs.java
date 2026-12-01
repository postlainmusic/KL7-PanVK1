package com.postlain.platform;

import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BundledCatalogs {
    public static final List<String> LANGUAGES = Collections.unmodifiableList(Arrays.asList("en", "vi"));
    private static final Pattern STRING = Pattern.compile(
            "\"(?:[^\"\\\\\\x00-\\x1F]|\\\\(?:[\"\\\\/bfnrt]|u[0-9a-fA-F]{4}))*\"");

    private BundledCatalogs() {}

    public static void register(LinguaRuntime runtime, String tag, InputStream input) throws IOException {
        runtime.register(tag, read(tag, input));
    }

    public static void registerSystemMessages(LinguaRuntime runtime, String tag, InputStream input) throws IOException {
        runtime.registerBundledMessages(tag, read(tag, input));
    }

    private static Map<String, String> read(String tag, InputStream input) throws IOException {
        if (input == null) throw new IOException("Missing bundled catalog: " + tag);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int count;
        while ((count = input.read(chunk)) != -1) {
            if (bytes.size() + count > 256 * 1024) throw new IOException("Catalog too large");
            bytes.write(chunk, 0, count);
        }
        String json = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        return new Parser(json).parse();
    }

    private static final class Parser {
        private final String json;
        private int offset;

        private Parser(String json) { this.json = json; }

        private Map<String, String> parse() throws IOException {
            Map<String, String> messages = new LinkedHashMap<>();
            require('{');
            if (!take('}')) {
                do {
                    String key = string();
                    require(':');
                    if (messages.putIfAbsent(key, string()) != null) {
                        throw new IOException("Duplicate catalog key");
                    }
                } while (take(','));
                require('}');
            }
            whitespace();
            if (offset != json.length()) throw new IOException("Unexpected content after catalog");
            return messages;
        }

        private void whitespace() {
            while (offset < json.length() && " \t\r\n".indexOf(json.charAt(offset)) >= 0) offset++;
        }

        private boolean take(char token) {
            whitespace();
            if (offset == json.length() || json.charAt(offset) != token) return false;
            offset++;
            return true;
        }

        private void require(char token) throws IOException {
            if (!take(token)) throw new IOException("Invalid catalog at character " + offset);
        }

        private String string() throws IOException {
            whitespace();
            Matcher match = STRING.matcher(json).region(offset, json.length());
            if (!match.lookingAt()) throw new IOException("Invalid catalog string at character " + offset);
            String encoded = match.group();
            offset = match.end();
            StringBuilder decoded = new StringBuilder(encoded.length());
            for (int i = 1; i < encoded.length() - 1; i++) {
                char character = encoded.charAt(i);
                if (character != '\\') {
                    decoded.append(character);
                    continue;
                }
                char escaped = encoded.charAt(++i);
                switch (escaped) {
                    case 'b': decoded.append('\b'); break;
                    case 'f': decoded.append('\f'); break;
                    case 'n': decoded.append('\n'); break;
                    case 'r': decoded.append('\r'); break;
                    case 't': decoded.append('\t'); break;
                    case 'u':
                        decoded.append((char) Integer.parseInt(encoded.substring(i + 1, i + 5), 16));
                        i += 4;
                        break;
                    default: decoded.append(escaped);
                }
            }
            return decoded.toString();
        }
    }
}
