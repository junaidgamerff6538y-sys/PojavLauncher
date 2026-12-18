package net.kdt.pojavlaunch.utils;

import android.util.Log;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.UUID;

public final class LocalSkinServer implements AutoCloseable {
    private static final String TAG = "LocalSkinServer";
    private final ServerSocket mServerSocket;
    private final File mSkinFile;
    private final String mRequestPath;
    private final Thread mServerThread;

    private LocalSkinServer(ServerSocket serverSocket, File skinFile) {
        mServerSocket = serverSocket;
        mSkinFile = skinFile;
        mRequestPath = "/" + UUID.randomUUID() + "/skin.png";
        mServerThread = new Thread(this::serve, TAG);
        mServerThread.setDaemon(true);
        mServerThread.start();
    }

    public static LocalSkinServer start(File skinFile) throws IOException {
        if (!skinFile.isFile()) throw new IOException("Custom skin file is missing");
        ServerSocket serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0));
        return new LocalSkinServer(serverSocket, skinFile);
    }

    public String getSkinUrl() {
        return "http://127.0.0.1:" + mServerSocket.getLocalPort() + mRequestPath;
    }

    private void serve() {
        while (!mServerSocket.isClosed()) {
            try (Socket client = mServerSocket.accept()) {
                respond(client);
            } catch (SocketException e) {
                if (!mServerSocket.isClosed()) Log.w(TAG, "Local skin request failed", e);
            } catch (IOException e) {
                Log.w(TAG, "Local skin request failed", e);
            }
        }
    }

    private void respond(Socket client) throws IOException {
        client.setSoTimeout(5000);
        BufferedInputStream input = new BufferedInputStream(client.getInputStream());
        BufferedOutputStream output = new BufferedOutputStream(client.getOutputStream());
        String requestLine = readLine(input);
        while (!readLine(input).isEmpty()) {
            // Consume request headers before sending the image.
        }

        if (requestLine == null || !requestLine.startsWith("GET " + mRequestPath + " ")) {
            output.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    .getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            output.flush();
            return;
        }

        output.write(("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: "
                + mSkinFile.length() + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n")
                .getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        try (FileInputStream skinInput = new FileInputStream(mSkinFile)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = skinInput.read(buffer)) != -1) output.write(buffer, 0, count);
        }
        output.flush();
    }

    private static String readLine(BufferedInputStream input) throws IOException {
        StringBuilder line = new StringBuilder();
        int value;
        while ((value = input.read()) != -1 && value != '\n') {
            if (value != '\r') line.append((char) value);
            if (line.length() > 4096) throw new IOException("HTTP header line is too long");
        }
        return line.toString();
    }

    @Override
    public void close() throws IOException {
        mServerSocket.close();
        mServerThread.interrupt();
    }
}
