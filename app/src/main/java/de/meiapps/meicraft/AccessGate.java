package de.meiapps.meicraft;

import android.app.AlertDialog;
import android.content.*;
import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Device-local family test pause. No identity or world data in the request. */
final class AccessGate {
    static Callable<String> source = AccessGate::download;
    private final MainActivity a;
    private final SharedPreferences prefs;
    private final String id;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Runnable poll = this::refresh;
    private boolean foreground, checking, first=true, reachable;
    volatile boolean blocked;
    private AlertDialog screen;

    AccessGate(MainActivity activity) {
        a=activity;
        prefs=a.getSharedPreferences("test-access",0);
        String existing=prefs.getString("id",null);
        if(existing==null){
            existing=UUID.randomUUID().toString().replace("-","").substring(0,16).toUpperCase(Locale.ROOT);
            prefs.edit().putString("id",existing).apply();
        }
        id=existing;
        blocked=prefs.getBoolean("blocked",false);
    }

    private static String download() throws IOException {
        return download(false);
    }
    private static String download(boolean direct) throws IOException {
        URL url=new URL(direct?"https://api.github.com/repos/pehab/MeiCraft/contents/docs/spielzugang.json?ref=main":
            "https://raw.githubusercontent.com/pehab/MeiCraft/main/docs/spielzugang.json?minute="+System.currentTimeMillis()/60000);
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        if(direct)c.setRequestProperty("Accept","application/vnd.github.raw+json");
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(2500);
        c.setReadTimeout(2500);
        try {
            if(c.getResponseCode()!=200)throw new IOException();
            try(InputStream in=c.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
                byte[] buffer=new byte[1024];
                for(int n;(n=in.read(buffer))!=-1;){
                    if(data.size()+n>16384)throw new IOException();
                    data.write(buffer,0,n);
                }
                return data.toString("UTF-8");
            }
        }finally{c.disconnect();}
    }

    // Only a complete, newer policy can replace the last known decision.
    static boolean accept(SharedPreferences p,String id,String json){
        if(json==null)return false;
        try(JsonReader r=new JsonReader(new StringReader(json))){
            long revision=0;
            boolean locked=false,tester=false;
            Set<String> seen=new HashSet<>();
            r.beginObject();
            while(r.hasNext()){
                String key=r.nextName();
                if(!seen.add(key))return false;
                switch(key){
                    case "revision":
                        if(r.peek()!=JsonToken.NUMBER)return false;
                        revision=r.nextLong();break;
                    case "locked":
                        if(r.peek()!=JsonToken.BOOLEAN)return false;
                        locked=r.nextBoolean();break;
                    case "testers":
                        r.beginArray();
                        while(r.hasNext()){
                            if(r.peek()!=JsonToken.STRING)return false;
                            String code=r.nextString();
                            if(!code.matches("[A-F0-9]{16}"))return false;
                            if(code.equals(id))tester=true;
                        }
                        r.endArray();break;
                    default:return false;
                }
            }
            r.endObject();
            if(r.peek()!=JsonToken.END_DOCUMENT||seen.size()!=3||revision<1)return false;
            long previous=p.getLong("revision",0);
            boolean block=locked&&!tester;
            if(revision<=previous)return revision==previous&&block==p.getBoolean("blocked",false)&&locked==p.getBoolean("locked",false);
            p.edit().putLong("revision",revision).putBoolean("blocked",block).putBoolean("locked",locked).apply();
            return true;
        }catch(IOException|RuntimeException invalid){return false;}
    }

    void resume(){
        foreground=true;
        refresh();
    }
    void pause(){
        foreground=false;
        a.handler.removeCallbacks(poll);
    }
    void close(){
        pause();
        worker.shutdownNow();
        if(screen!=null)screen.dismiss();
    }
    private void refresh(){refresh(false);}
    private void refresh(boolean manual){
        if(!foreground)return;
        a.handler.removeCallbacks(poll);
        a.handler.postDelayed(poll,60000);
        if(checking){render();return;}
        checking=true;
        render();
        worker.execute(()->{
            String fresh=null;
            if(manual)try{fresh=download(true);}catch(IOException ignored){/* regular endpoint below */}
            String direct=fresh;
            String result=null;
            try{result=source.call();}catch(Exception offline){/* retain cached policy */}
            String data=result;
            a.handler.post(()->{
                if(worker.isShutdown()||a.isFinishing())return;
                reachable=accept(prefs,id,data);
                if(direct!=null)reachable=accept(prefs,id,direct)||reachable;
                checking=false;
                first=false;
                boolean before=blocked;
                blocked=prefs.getBoolean("blocked",false);
                if(blocked&&!before){
                    a.paused=true;
                    a.game.clearInput();
                    a.kids.stop();
                    if(a.online!=null&&a.online.active())a.online.leave();
                    else a.save();
                }
                if(before&&!blocked)a.resumePlay();
                render();
            });
        });
    }
    private void copy(){
        ClipboardManager clipboard=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("meiCraft",id));
        a.toast("Testkennung kopiert");
    }
    void info(){
        new AlertDialog.Builder(a).setTitle("Testzugang")
            .setMessage((prefs.getBoolean("locked",false)?"Als Tester freigegeben":"Spiel frei")+"\n\nTestkennung dieses Geräts\n"+id+"\n\nBei einer Freigabe steht diese zufällige Kennung öffentlich auf GitHub.")
            .setPositiveButton("Kennung kopieren",(d,n)->copy()).setNegativeButton("Zurück",null).show();
    }
    private void render(){
        if(!first&&!blocked){
            if(screen!=null){screen.dismiss();screen=null;}
            return;
        }
        if(!foreground||a.isFinishing())return;
        if(screen==null){
            screen=new AlertDialog.Builder(a).setTitle("meiCraft").setMessage("Zugang wird geprüft …")
                .setCancelable(false).setNeutralButton("Kennung kopieren",null)
                .setNegativeButton("Schließen",(d,n)->a.finish()).setPositiveButton("Erneut prüfen",null).show();
            screen.getButton(-3).setOnClickListener(v->copy());
            screen.getButton(-1).setOnClickListener(v->refresh(true));
        }
        screen.getButton(-1).setEnabled(!checking);
        if(blocked){
            screen.setTitle("🔒 meiCraft macht Pause");
            screen.setMessage("Wir testen gerade. Deine Welten bleiben erhalten.\n\nTestkennung dieses Geräts\n"+id+
                "\nStand "+prefs.getLong("revision",0)+(checking?"\n\nPrüfe Freigabe …":reachable?"\n\nWir prüfen jede Minute, ob du wieder spielen kannst.":"\n\nFreigabe nicht erreichbar. Die Pause bleibt aktiv."));
        }
    }
}
