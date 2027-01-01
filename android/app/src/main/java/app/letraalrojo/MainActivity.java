package app.letraalrojo;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.google.android.gms.nearby.Nearby;
import com.google.android.gms.nearby.connection.AdvertisingOptions;
import com.google.android.gms.nearby.connection.ConnectionInfo;
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback;
import com.google.android.gms.nearby.connection.ConnectionResolution;
import com.google.android.gms.nearby.connection.ConnectionsClient;
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo;
import com.google.android.gms.nearby.connection.DiscoveryOptions;
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback;
import com.google.android.gms.nearby.connection.Payload;
import com.google.android.gms.nearby.connection.PayloadCallback;
import com.google.android.gms.nearby.connection.PayloadTransferUpdate;
import com.google.android.gms.nearby.connection.Strategy;

import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Muestra el juego web y le presta la conexión entre celulares cercanos (Nearby Connections). */
public class MainActivity extends Activity {
    private static final String SITIO = "letra.app.local";
    private static final String SERVICIO = "app.letraalrojo";
    private static final int MAX_INVITADOS = 5;

    private WebView web;
    private ConnectionsClient red;
    private boolean anfitrion;
    private String codigo = "";
    private String nombre = "";
    private Runnable pendiente;
    private final Map<String, String> entrando = new HashMap<>();
    private final Set<String> conectados = new HashSet<>();

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        red = Nearby.getConnectionsClient(this);
        web = new WebView(this);
        web.setBackgroundColor(0xFF140B07);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.addJavascriptInterface(new Puente(), "Nativo");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!SITIO.equals(u.getHost())) return null;
                String ruta = u.getPath() == null || u.getPath().equals("/") ? "index.html" : u.getPath().substring(1);
                try {
                    return new WebResourceResponse(tipo(ruta), "utf-8", getAssets().open(ruta));
                } catch (IOException e) {
                    return new WebResourceResponse("text/plain", "utf-8", 404, "No encontrado", null, null);
                }
            }

            // Los enlaces externos se abren en el navegador: el puente nativo queda solo para el juego.
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (SITIO.equals(r.getUrl().getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()));
                } catch (RuntimeException ignorado) {
                    // Sin navegador instalado.
                }
                return true;
            }
        });
        setContentView(web);
        web.loadUrl("https://" + SITIO + "/");
    }

    private static String tipo(String ruta) {
        if (ruta.endsWith(".html")) return "text/html";
        if (ruta.endsWith(".css")) return "text/css";
        if (ruta.endsWith(".js")) return "text/javascript";
        if (ruta.endsWith(".webp")) return "image/webp";
        if (ruta.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    @Override
    protected void onDestroy() {
        cortar();
        web.destroy();
        super.onDestroy();
    }

    // Atrás: primero lo atiende el juego (cerrar un menú, confirmar si se sale del grupo).
    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.atras ? atras() : false", r -> {
            if (!"true".equals(r)) finish();
        });
    }

    /** Lo que el juego puede pedirle a Android. Las llamadas llegan en otro hilo. */
    private class Puente {
        @JavascriptInterface
        public void crear(String c) {
            runOnUiThread(() -> conPermisos(() -> {
                cortar();
                anfitrion = true;
                codigo = c;
                red.startAdvertising(c, SERVICIO, conexion, new AdvertisingOptions.Builder().setStrategy(Strategy.P2P_STAR).build())
                        .addOnFailureListener(e -> avisar("error", "", explicar(e)));
            }));
        }

        @JavascriptInterface
        public void unir(String c, String n) {
            runOnUiThread(() -> conPermisos(() -> {
                cortar();
                anfitrion = false;
                codigo = c;
                nombre = n;
                red.startDiscovery(SERVICIO, busqueda, new DiscoveryOptions.Builder().setStrategy(Strategy.P2P_STAR).build())
                        .addOnFailureListener(e -> avisar("error", "", explicar(e)));
            }));
        }

        @JavascriptInterface
        public void enviar(String m) {
            runOnUiThread(() -> {
                if (!conectados.isEmpty())
                    red.sendPayload(new ArrayList<>(conectados), Payload.fromBytes(m.getBytes(StandardCharsets.UTF_8)));
            });
        }

        @JavascriptInterface
        public void salir() {
            runOnUiThread(MainActivity.this::cortar);
        }
    }

    private void cortar() {
        red.stopAdvertising();
        red.stopDiscovery();
        red.stopAllEndpoints();
        conectados.clear();
        entrando.clear();
    }

    private final EndpointDiscoveryCallback busqueda = new EndpointDiscoveryCallback() {
        @Override
        public void onEndpointFound(String id, DiscoveredEndpointInfo info) {
            if (!info.getEndpointName().equals(codigo)) return;
            red.requestConnection(nombre + "|" + codigo, id, conexion)
                    .addOnFailureListener(e -> avisar("error", "", explicar(e)));
        }

        @Override
        public void onEndpointLost(String id) {
        }
    };

    private final ConnectionLifecycleCallback conexion = new ConnectionLifecycleCallback() {
        @Override
        public void onConnectionInitiated(String id, ConnectionInfo info) {
            String n = info.getEndpointName();
            if (anfitrion) {
                if (!n.endsWith("|" + codigo) || conectados.size() >= MAX_INVITADOS) {
                    red.rejectConnection(id);
                    return;
                }
                entrando.put(id, n.substring(0, n.length() - codigo.length() - 1));
            }
            red.acceptConnection(id, mensajes);
        }

        @Override
        public void onConnectionResult(String id, ConnectionResolution r) {
            String n = entrando.remove(id);
            if (!r.getStatus().isSuccess()) {
                if (!anfitrion) avisar("error", "", "El grupo no aceptó la conexión. Probá de nuevo.");
                return;
            }
            conectados.add(id);
            if (anfitrion) {
                avisar("entra", id, n == null ? "" : n);
            } else {
                red.stopDiscovery();
                avisar("unido", id, "");
            }
        }

        @Override
        public void onDisconnected(String id) {
            if (conectados.remove(id)) avisar("sale", id, "");
        }
    };

    private final PayloadCallback mensajes = new PayloadCallback() {
        @Override
        public void onPayloadReceived(String id, Payload p) {
            byte[] b = p.asBytes();
            if (b != null) avisar("msg", id, new String(b, StandardCharsets.UTF_8));
        }

        @Override
        public void onPayloadTransferUpdate(String id, PayloadTransferUpdate u) {
        }
    };

    private void avisar(String evento, String id, String dato) {
        runOnUiThread(() -> web.evaluateJavascript(
                "red(" + JSONObject.quote(evento) + "," + JSONObject.quote(id) + "," + JSONObject.quote(dato) + ")", null));
    }

    private static String explicar(Exception e) {
        return "No se pudo conectar. Revisá que el Bluetooth esté encendido (y la ubicación, en Android 12 o anterior). Detalle: " + e.getMessage();
    }

    private void conPermisos(Runnable accion) {
        List<String> piden = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            piden.add(Manifest.permission.BLUETOOTH_ADVERTISE);
            piden.add(Manifest.permission.BLUETOOTH_CONNECT);
            piden.add(Manifest.permission.BLUETOOTH_SCAN);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            piden.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        } else {
            piden.add(Manifest.permission.ACCESS_COARSE_LOCATION);
            piden.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        piden.removeIf(p -> checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED);
        if (piden.isEmpty()) {
            accion.run();
            return;
        }
        pendiente = accion;
        requestPermissions(piden.toArray(new String[0]), 1);
    }

    @Override
    public void onRequestPermissionsResult(int pedido, String[] permisos, int[] r) {
        super.onRequestPermissionsResult(pedido, permisos, r);
        Runnable accion = pendiente;
        pendiente = null;
        boolean todos = r.length > 0;
        for (int x : r) todos &= x == PackageManager.PERMISSION_GRANTED;
        if (todos && accion != null) accion.run();
        else avisar("error", "", "Sin esos permisos no se puede jugar entre varios celulares.");
    }
}
