package com.chernegasergiy.xauth.common.geoip;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.config.XAuthConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.logging.Level;

/**
 * Blocks connections by country, as configured under {@code geoip} in {@code config.yml}.
 * Countries come from ip-api.com; private and reserved addresses count as the {@code LOCALHOST} country.
 */
public final class GeoIpFilter {

    private static final String API_URL = "http://ip-api.com/json/";
    private static final int TIMEOUT_MILLIS = 5000;
    private static final String LOCALHOST = "LOCALHOST";

    private final XAuthCore core;

    public GeoIpFilter(XAuthCore core) {
        this.core = core;
    }

    /**
     * Looks up the address and blocks for up to the lookup timeout, so never call it on the main thread.
     * When the lookup fails, the player may join, as in xauth-pmmp.
     *
     * @return the kick message, or {@code null} when the player may join.
     */
    public String check(String ipAddress) {
        XAuthConfig config = core.config();
        if (!config.geoipEnabled() || ipAddress.isEmpty()) {
            return null;
        }
        InetAddress address;
        try {
            address = InetAddress.getByName(ipAddress);
        } catch (IOException e) {
            return null;
        }
        if (isLocal(address)) {
            return isBlocked(config, LOCALHOST) ? core.translator().translateDefault("messages.geoip.kick.local") : null;
        }

        String countryCode;
        try {
            countryCode = lookupCountry(config, ipAddress);
        } catch (IOException | GeneralSecurityException e) {
            core.platform().log(Level.WARNING, "[XAuth GeoIP] Failed to fetch geo data for " + ipAddress + ": " + e.getMessage());
            return null;
        }
        if (countryCode == null) {
            core.platform().log(Level.WARNING, "[XAuth GeoIP] Invalid response from API for " + ipAddress);
            return null;
        }
        return isBlocked(config, countryCode) ? core.translator().translateDefault("messages.geoip.kick.country") : null;
    }

    private static boolean isBlocked(XAuthConfig config, String country) {
        boolean listed = config.geoipCountryList().contains(country);
        return config.geoipMode().equals("whitelist") ? !listed : listed;
    }

    private static boolean isLocal(InetAddress address) {
        return address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address instanceof Inet6Address && (address.getAddress()[0] & 0xfe) == 0xfc;
    }

    /**
     * Sends the request over a plain socket, because {@code java.net.http.HttpClient} cannot connect
     * to the addresses in {@code force-resolve-hosts} while keeping the original host name.
     *
     * @return the country code, or {@code null} when the response has none.
     */
    private static String lookupCountry(XAuthConfig config, String ipAddress) throws IOException, GeneralSecurityException {
        URI uri = URI.create(API_URL + ipAddress + "?fields=status,countryCode");
        String host = uri.getHost();
        boolean https = uri.getScheme().equals("https");
        int port = uri.getPort() != -1 ? uri.getPort() : https ? 443 : 80;

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(config.geoipForceResolveHosts().getOrDefault(host, host), port), TIMEOUT_MILLIS);
            socket.setSoTimeout(TIMEOUT_MILLIS);
            Socket channel = https ? wrapTls(config, socket, host, port) : socket;

            OutputStream out = channel.getOutputStream();
            out.write(("GET " + uri.getRawPath() + "?" + uri.getRawQuery() + " HTTP/1.1\r\n"
                    + "Host: " + host + "\r\n"
                    + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.flush();
            String response = new String(channel.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

            String statusLine = response.lines().findFirst().orElse("");
            int bodyStart = response.indexOf("\r\n\r\n");
            if (!statusLine.matches("HTTP/\\d(\\.\\d)? 200\\b.*") || bodyStart < 0) {
                throw new IOException(statusLine.isEmpty() ? "empty response" : statusLine);
            }
            JsonObject data = JsonParser.parseString(response.substring(bodyStart + 4)).getAsJsonObject();
            if (!data.has("status") || !data.get("status").getAsString().equals("success") || !data.has("countryCode")) {
                return null;
            }
            return data.get("countryCode").getAsString();
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException e) {
            return null;
        }
    }

    /**
     * Starts TLS on the connected socket, trusting {@code custom-ca-bundle} when that file exists.
     */
    private static Socket wrapTls(XAuthConfig config, Socket socket, String host, int port) throws IOException, GeneralSecurityException {
        SSLContext context = SSLContext.getDefault();
        Path caBundle = Path.of(config.geoipCustomCaBundle());
        if (!config.geoipCustomCaBundle().isEmpty() && Files.isRegularFile(caBundle)) {
            KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
            trustStore.load(null, null);
            try (InputStream in = Files.newInputStream(caBundle)) {
                int index = 0;
                for (Certificate certificate : CertificateFactory.getInstance("X.509").generateCertificates(in)) {
                    trustStore.setCertificateEntry("ca-" + index++, certificate);
                }
            }
            TrustManagerFactory trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManagers.init(trustStore);
            context = SSLContext.getInstance("TLS");
            context.init(null, trustManagers.getTrustManagers(), null);
        }
        SSLSocket tls = (SSLSocket) context.getSocketFactory().createSocket(socket, host, port, true);
        SSLParameters parameters = tls.getSSLParameters();
        parameters.setEndpointIdentificationAlgorithm("HTTPS");
        tls.setSSLParameters(parameters);
        return tls;
    }
}
