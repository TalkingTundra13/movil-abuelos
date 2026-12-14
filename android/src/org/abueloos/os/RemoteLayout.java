package org.abueloos.os;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

final class RemoteLayout {
    static final List<String> OPTIONS = Arrays.asList("whatsapp","internet","youtube","maps","radio");
    private static final String BACKUP = "access_backup_v1";
    private static final String[][] TITLES = {
        {"phone","Llamar","Llama por teléfono a un contacto o a un número."},
        {"video","Videollamar","Llama con imagen a un familiar vinculado."},
        {"photos","Ver fotos","Muestra las fotos guardadas en el móvil."},
        {"camera","Hacer foto","Abre la cámara para tomar una foto."},
        {"lupa","Lupa","Amplía letras y objetos con la cámara."},
        {"bank","Banco","Abre la aplicación del banco."},
        {"sos","Urgencia","Acceso al aviso de emergencia."},
        {"more","Más cosas","Muestra los siguientes botones."},
        {"radio","Radio","Permite elegir y escuchar emisoras."},
        {"internet","Internet","Abre el navegador para buscar y leer páginas."},
        {"youtube","YouTube","Abre vídeos en la app o en el navegador."},
        {"maps","Mapas","Busca lugares en Google Maps. Requiere la app."},
        {"whatsapp","WhatsApp","Abre conversaciones y mensajes. Requiere la app."},
        {"ask","Preguntar","Permite hacer una pregunta por voz."}
    };

    static void inventory(Context c, Map<String,JSONObject> rows, String elder) {
        List<String> keys=new ArrayList<>();
        for (Tile t : Tile.homeTiles(c)) keys.add(t.key);
        List<List<String>> pages=Tile.pages(keys);
        boolean featured=false;
        for (String[] entry:TITLES) {
            String key=entry[0], title=entry[1], info=entry[2];
            int page=-1;
            for (int i=0;i<pages.size();i++) if (pages.get(i).contains(key)) { page=i;break; }
            if (page<0 && !OPTIONS.contains(key)) continue;
            try {
                String id="button:"+key;
                String prefix=page<0?"No visible":page==0?"Inicio":"Más cosas";
                rows.put(id,new JSONObject().put("elder_id",elder).put("item_id",id).put("kind","app")
                    .put("label",title).put("package_name","").put("url","").put("version_name","")
                    .put("is_system",true).put("hidden",page<0).put("approved",false)
                    .put("on_home",page>=0).put("button_label",prefix+" · "+info));
            } catch (org.json.JSONException ignored) { }
        }
    }

    private static SharedPreferences layout(Context c) {
        return c.createDeviceProtectedStorageContext().getSharedPreferences("abuelo_os_v2",Context.MODE_PRIVATE);
    }
    private static JSONObject snapshot(Context c) throws Exception {
        SharedPreferences p=layout(c);
        JSONObject snap=new JSONObject().put("binding",RemoteInventory.sha256(AbueloStore.elderId(c)+"\n"+RemoteStore.pairingCode(c)))
                .put("buttons",new JSONArray(RemoteStore.prefs(c).getString("buttons","[]")));
        for (String key:OPTIONS) if (p.contains("tile_"+key)) snap.put(key,p.getBoolean("tile_"+key,false));
        if (p.contains("tile_order")) snap.put("order",p.getString("tile_order",""));
        return snap;
    }
    private static boolean apply(Context c,JSONObject snap) throws Exception {
        SharedPreferences.Editor edit=layout(c).edit();
        for (String key:OPTIONS) {
            if (snap.has(key)) edit.putBoolean("tile_"+key,snap.getBoolean(key));
            else edit.remove("tile_"+key);
        }
        if (snap.has("order")) edit.putString("tile_order",snap.getString("order"));
        else edit.remove("tile_order");
        return edit.commit() && RemoteStore.prefs(c).edit().putString("buttons",snap.getJSONArray("buttons").toString()).commit();
    }
    private static boolean fits(Context c,JSONObject snap) throws Exception {
        JSONArray buttons=snap.getJSONArray("buttons");
        for (int i=0;i<buttons.length();i++) {
            RemoteStore.CustomButton b=RemoteStore.CustomButton.fromJson(buttons.getJSONObject(i));
            if (!RemoteApps.isOnHomeGrid(c,b.itemId)) return false;
        }
        return true;
    }

    static synchronized RemoteOrder.Outcome change(Context c,RemoteOrder cmd) {
        try {
            SharedPreferences p=RemoteStore.prefs(c);
            JSONObject current=snapshot(c);
            if ("access:save".equals(cmd.target) && "{}".equals(cmd.args)) {
                if (!p.edit().putString(BACKUP,current.toString()).commit()) throw new IllegalStateException();
                return RemoteOrder.Outcome.done("Copia de accesos guardada en su móvil.");
            }
            if ("access:restore".equals(cmd.target) && "{}".equals(cmd.args)) {
                JSONObject saved=new JSONObject(p.getString(BACKUP,"{}"));
                if (!current.getString("binding").equals(saved.optString("binding")))
                    return RemoteOrder.Outcome.rejected("Primero guarda una copia con este vínculo.");
                JSONArray buttons=saved.getJSONArray("buttons");
                for (int i=0;i<buttons.length();i++) {
                    RemoteStore.CustomButton b=RemoteStore.CustomButton.fromJson(buttons.getJSONObject(i));
                    if (!b.isWeb() && (RemoteApps.neverInKiosk(c,b.packageName) ||
                        RemoteStore.hiddenPackages(c).contains(b.packageName) || PackageOps.launchIntent(c,b.packageName)==null))
                        return RemoteOrder.Outcome.failed("Falta una app de la copia o está oculta. Revisa las apps.");
                }
                if (!apply(c,saved) || !fits(c,saved) || !p.edit().putString(BACKUP,current.toString()).commit()) {
                    apply(c,current);
                    return RemoteOrder.Outcome.failed("No se pudo recuperar la copia. Revisa el espacio para botones.");
                }
                RemoteState.changed(c);
                return RemoteOrder.Outcome.done("Accesos recuperados. Pulsa Recuperar otra vez para deshacer.");
            }
            if (cmd.target.startsWith("button:") && OPTIONS.contains(cmd.target.substring(7))
                    && cmd.args.matches("\\s*\\{\\s*\"visible\"\\s*:\\s*(true|false)\\s*\\}\\s*")) {
                String key=cmd.target.substring(7);
                boolean show=new JSONObject(cmd.args).getBoolean("visible");
                if (show && key.equals("whatsapp") && PackageOps.launchIntent(c,Tile.WHATSAPP)==null)
                    return RemoteOrder.Outcome.failed("Primero instala o muestra WhatsApp.");
                List<Tile> before=Tile.homeTiles(c);
                AbueloStore.setTileEnabled(c,key,show);
                Set<String> after=new HashSet<>();
                for (Tile t:Tile.homeTiles(c)) after.add(t.key);
                boolean ok=after.contains(key)==show;
                for (Tile t:before) if (!t.key.equals(key) && !after.contains(t.key)) ok=false;
                if (!ok) {
                    apply(c,current);
                    return RemoteOrder.Outcome.failed("No se cambió. Comprueba que la app esté disponible y haya espacio.");
                }
                RemoteState.changed(c);
                return RemoteOrder.Outcome.done(show?"Botón visible.":"Botón oculto. La app se conserva.");
            }
            return RemoteOrder.Outcome.rejected("Este acceso no admite ese cambio.");
        } catch (Exception e) {
            return RemoteOrder.Outcome.failed("Error al cambiar los accesos. Actualiza la lista.");
        }
    }
}
