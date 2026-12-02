package lk.ac.kln.hallsync.web;

import lk.ac.kln.hallsync.LocalConnection;
import com.sun.net.httpserver.*;
import java.io.IOException;
import java.net.*;
import java.nio.file.Path;
import java.util.concurrent.*;

/** Test-only transport for the existing API regression checks. */
public final class WebServer implements AutoCloseable {
    private final HttpServer server;
    private final ExecutorService workers=Executors.newFixedThreadPool(8);
    private final LocalConnection state;
    private final String publicOrigin;
    public WebServer(Path settings,int port) throws IOException {
        this(settings,port,null);
    }
    public WebServer(Path settings,int port,String publicOrigin) throws IOException {
        this.publicOrigin=PublicOrigin.validate(publicOrigin);
        state=new LocalConnection(settings);
        if(this.publicOrigin!=null&&!state.ready())throw new IllegalStateException("Connect MySQL locally before enabling shared access.");
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),32);
        String origin="http://127.0.0.1:"+server.getAddress().getPort();
        server.createContext("/api/",new ApiHandler(state,new BrowserSessions(this.publicOrigin!=null),origin,this.publicOrigin));server.createContext("/",this::asset);server.setExecutor(workers);
    }
    public void start() { server.start(); }
    public URI address() { return URI.create("http://127.0.0.1:"+server.getAddress().getPort()); }
    public URI browserAddress() { return publicOrigin==null?address():URI.create(publicOrigin); }
    public LocalConnection state() { return state; }
    private void asset(HttpExchange exchange) throws IOException {
        try {
            ApiHandler.securityHeaders(exchange);
            exchange.sendResponseHeaders(404, -1);
        } finally {
            exchange.close();
        }
    }
    @Override public void close() { server.stop(0);workers.shutdownNow(); }
}
