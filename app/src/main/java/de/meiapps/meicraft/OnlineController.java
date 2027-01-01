package de.meiapps.meicraft;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.util.AtomicFile;
import android.widget.*;
import com.google.zxing.common.BitMatrix;
import org.json.*;
import java.util.*;

/** Online lobby and lifecycle, deliberately separate from local world persistence. */
final class OnlineController {
    final MainActivity activity;
    volatile OnlineSession session;
    World localWorld;SavedWorld localEntry;AtomicFile localFile;int localSlot;
    AlertDialog progress,workbenchDialog;ArrayAdapter<String> workbenchAdapter;
    OnlineController(MainActivity activity){this.activity=activity;}
    boolean active(){return session!=null;}
    void lobby(){
        if(activity.busy)return;
        if(active()){players();return;}
        activity.paused=true;
        new Kids.Builder(activity).setTitle("Gemeinsam bauen").setMessage("Gemeinsame Bauwelten mit begrenzten Rohstoffen, Werkzeugen und Werkbank. Ihr startet zu Fuß. Die Welt wird beim Weiterlaufen ohne Gebietswechsel nachgeladen und hat friedliche Nächte.")
            .setPositiveButton("Neue Online-Welt",(d,n)->activity.handler.post(this::createForm))
            .setNeutralButton("Beitreten / Öffnen",(d,n)->activity.handler.post(this::joinMenu))
            .setNegativeButton("Zurück",null).setOnDismissListener(d->activity.resumePlay()).show();
    }
    LinearLayout form(){LinearLayout form=new LinearLayout(activity);form.setOrientation(LinearLayout.VERTICAL);int pad=Math.round(20*activity.getResources().getDisplayMetrics().density);form.setPadding(pad,0,pad,0);return form;}
    EditText input(LinearLayout form,String hint,String value,int limit){EditText input=new EditText(activity);input.setSingleLine();input.setHint(hint);input.setText(value);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(limit)});form.addView(input);return input;}
    ScrollView scrollForm(LinearLayout form){ScrollView scroll=new ScrollView(activity);scroll.addView(form);return scroll;}
    String savedName(){return activity.getSharedPreferences("online-worlds",0).getString("player","");}
    void createForm(){
        LinearLayout form=form();EditText worldName=input(form,"Name der Online-Welt","Familienwelt",48),player=input(form,"Dein Spielername",savedName(),24);
        activity.kids.addDice(form,worldName,Kids.WORLDS,false);activity.kids.addDice(form,player,Kids.PLAYERS,true);
        ArtTools.palette(activity,form,player);Spinner size=new Spinner(activity);size.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"192 × 192 Blöcke · zusammenhängend","288 × 288 Blöcke · zusammenhängend","384 × 384 Blöcke · große Reise"}));form.addView(size);Kids.Landscape landscape=activity.landscape(form);
        AlertDialog dialog=new Kids.Builder(activity).setTitle("Neue Online-Bauwelt").setView(scrollForm(form)).setPositiveButton("Erstellen",null).setNegativeButton("Abbrechen",null).create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{OnlineWorld.playerName(player.getText().toString());if(worldName.getText().toString().trim().isEmpty())throw new IllegalArgumentException("Bitte einen Weltnamen eingeben.");dialog.dismiss();connect(new OnlineWorld(OnlineWorld.villageId(landscape.getSelectedItemPosition()),OnlineWorld.randomId()),player.getText().toString(),true,worldName.getText().toString(),size.getSelectedItemPosition()+2);}catch(IllegalArgumentException e){player.setError(e.getMessage());}});
    }
    void joinMenu(){
        List<String> ids=new ArrayList<>(),labels=new ArrayList<>();labels.add("Einladungs-QR scannen");labels.add("Einladung als Text eingeben");labels.add("Online-Diagnose");
        try{JSONObject saved=new JSONObject(activity.getSharedPreferences("online-worlds",0).getString("worlds","{}"));Iterator<String> keys=saved.keys();while(keys.hasNext()){String id=keys.next();ids.add(id);labels.add(saved.getString(id));}}catch(JSONException ignored){/* Empty recent list. */}
        new Kids.Builder(activity).setTitle("Online-Welten").setItems(labels.toArray(new String[0]),(d,n)->{if(n==0)scan();else if(n==1)joinForm(null);else if(n==2)diagnostics();else joinForm(new OnlineWorld(ids.get(n-3),"00000000000000000000000000000000"));}).setNegativeButton("Zurück",null).show();
    }
    @SuppressWarnings("deprecation")
    void scan(){activity.startActivityForResult(new Intent(activity,OnlineInviteActivity.class),OnlineInviteActivity.REQUEST);}
    void joinForm(OnlineWorld supplied){
        LinearLayout form=form();EditText player=input(form,"Dein Spielername",savedName(),24),invite=supplied==null?input(form,"Einladungstext","",128):null;
        activity.kids.addDice(form,player,Kids.PLAYERS,true);
        ArtTools.palette(activity,form,player);AlertDialog.Builder builder=new Kids.Builder(activity).setTitle("Online-Welt betreten").setView(scrollForm(form)).setPositiveButton("Verbinden",null).setNegativeButton("Abbrechen",null);
        if(supplied!=null)builder.setNeutralButton("Aus Liste entfernen",(d,n)->forgetWorld(supplied.id));
        AlertDialog dialog=builder.create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{OnlineWorld parsed=supplied!=null?supplied:OnlineWorld.decode(invite.getText().toString().trim());String name=OnlineWorld.playerName(player.getText().toString());dialog.dismiss();connect(parsed,name,false,"",2);}catch(IllegalArgumentException e){if(invite!=null)invite.setError(e.getMessage());else player.setError(e.getMessage());}});
    }
    void forgetWorld(String id){
        try{android.content.SharedPreferences prefs=activity.getSharedPreferences("online-worlds",0);JSONObject saved=new JSONObject(prefs.getString("worlds","{}"));saved.remove(id);prefs.edit().putString("worlds",saved.toString()).apply();activity.toast("Eintrag aus der Liste entfernt.");}
        catch(JSONException e){activity.toast("Weltenliste konnte nicht gelesen werden.");}
    }
    void travel(World from){
        OnlineSession current=session;
        if(current==null||current.world!=from||current.closed||current.pending||!current.healthy||current.streaming){
            activity.toast("Warte auf die Verbindung und versuche es unter Transport erneut.");return;
        }
        android.content.SharedPreferences prefs=activity.getSharedPreferences("moon-routes",0);
        OnlineWorld destination;
        boolean provision=false;
        String label="";
        if(from.moon){
            String parent=prefs.getString(current.invitation.id,null);
            if(parent==null){activity.toast("Öffne deine Heimatwelt über die Online-Welten.");return;}
            destination=new OnlineWorld(parent,"00000000000000000000000000000000");
        }else{
            destination=current.invitation.satellite();
            // The route stores IDs only. Normal membership checks still apply on both sides.
            prefs.edit().putString(destination.id,current.invitation.id).apply();
            provision=current.owner();
            label="Mond · "+current.name.substring(0,Math.min(39,current.name.length()));
        }
        String player=current.playerName;
        leave();
        connect(destination,player,false,label,2,true,provision);
    }
    void connect(OnlineWorld invitation,String player,boolean create,String name,int side){
        connect(invitation,player,create,name,side,false,false);
    }
    private void connect(OnlineWorld invitation,String player,boolean create,String name,int side,boolean journey,boolean provision){
        if(active()||activity.busy)return;
        activity.save();localWorld=activity.world;localEntry=activity.active;localFile=activity.file;localSlot=activity.slot;
        activity.busy=true;activity.paused=true;
        try{
            FirebaseRest firebase=new FirebaseRest(activity);
            LinearLayout panel=new LinearLayout(activity);
            panel.setOrientation(LinearLayout.VERTICAL);
            int pad=Math.round(24*activity.getResources().getDisplayMetrics().density);
            panel.setPadding(pad,pad/2,pad,pad/2);
            TextView detail=new TextView(activity);
            detail.setText(activity.getString(R.string.loading_login));
            ProgressBar bar=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);
            bar.setIndeterminate(true);
            panel.addView(detail);
            panel.addView(bar,new LinearLayout.LayoutParams(-1,-2));
            OnlineSession next=new OnlineSession(activity,firebase,invitation,player,new OnlineSession.Listener(){
                public void progress(String phase,int done,int total){
                    detail.setText(total>0&&done<total?activity.getString(R.string.loading_area,phase,done+1,total):phase);
                    bar.setIndeterminate(total==0);
                    if(total>0){bar.setMax(total);bar.setProgress(done);}
                }
                public void loaded(World world,String worldName){
                    OnlineSession current=session;if(current==null||current.closed)return;
                    progress(activity.getString(R.string.loading_draw),0,0);
                    activity.game.gl.queueEvent(()->{
                        if(session!=current||current.closed)return;
                        synchronized(world){
                            activity.game.replace(world);
                            activity.game.drives.step(world,0);
                            world.tracks.link(world);
                            world.art.refresh(world,activity.game.art.now());
                        }
                        activity.game.renderer.afterFirstFrame=()->{
                            if(session!=current||current.closed)return;
                            activity.world=world;activity.file=null;activity.active=null;
                            activity.busy=false;activity.hideHome();activity.paused=false;
                            dismissProgress();activity.toast(worldName+" · "+(current.side*World.W)+" × "+(current.side*World.D)+" Blöcke");
                        };
                        activity.game.gl.requestRender();
                    });
                }
                public void problem(String message,boolean fatal){
                    if(fatal&&session!=null&&session.deletionOnly&&session.owner()){
                        dismissProgress();activity.busy=false;
                        new Kids.Builder(activity).setTitle(session.name).setMessage(message).setPositiveButton("Welt löschen",(d,n)->activity.handler.post(()->confirmDelete(session))).setNegativeButton("Zurück",(d,n)->leave()).setOnCancelListener(d->leave()).show();return;
                    }
                    if(fatal){leave();AlertDialog.Builder error=new Kids.Builder(activity).setTitle("Online-Welt").setMessage(message).setPositiveButton("OK",null).setNeutralButton("Diagnose",(d,n)->diagnostics());
                        if(!create)error.setNegativeButton("Eintrag entfernen",(d,n)->forgetWorld(invitation.id));error.show();}
                    else activity.game.message(message);
                }
            });session=next;
            progress=new Kids.Builder(activity).setTitle("Online-Welt wird geladen").setView(panel).setCancelable(false).setNegativeButton("Abbrechen",(d,n)->leave()).show();
            next.moonArrival=journey&&invitation.lunar();
            next.provisionMoon=provision;
            next.start(create,name,side);
        }catch(Exception e){leave();activity.toast("Firebase-Konfiguration konnte nicht geladen werden.");}
    }
    void dismissProgress(){if(progress!=null){progress.dismiss();progress=null;}}
    void leave(){
        if(workbenchDialog!=null){workbenchDialog.dismiss();workbenchDialog=null;}
        OnlineSession old=session;session=null;if(old!=null)old.close();dismissProgress();activity.busy=false;
        activity.world=localWorld;activity.active=localEntry;activity.file=localFile;activity.slot=localSlot;
        World restored=localWorld;activity.game.gl.queueEvent(()->activity.game.replace(restored));activity.game.gl.requestRender();activity.showHome();
    }
    void menu(){
        OnlineSession current=session;if(current==null||activity.busy)return;activity.paused=true;activity.game.clearInput();
        new PlayMenu(activity.game).main(current);
    }
    void diagnostics(){
        activity.paused=true;activity.game.clearInput();
        World currentWorld=activity.game.world;
        String villageReport="";
        if(currentWorld!=null&&currentWorld.online)synchronized(currentWorld){
            villageReport=(currentWorld.village==null?"Dorf · Welt ohne Dorf":currentWorld.village.report(currentWorld))+"\n";
        }
        String report="App-Version: "+activity.versionName()+" · Android "+android.os.Build.VERSION.RELEASE+"\n"+villageReport+FirebaseRest.DIAGNOSTICS.report()+"\n"+activity.game.renderer.metrics.report()+"\nZuletzt gespeicherter Fehler (auch nach Neustart):\n"+activity.getSharedPreferences("online-diagnostics",0).getString("lastError","Keiner.")+"\n\nGesicherte Zähler beim letzten Fehler:\n"+activity.getSharedPreferences("online-diagnostics",0).getString("failureReport","Noch kein Bericht gespeichert.");
        android.widget.TextView text=new android.widget.TextView(activity);text.setText(report);text.setTextIsSelectable(true);int pad=(int)(20*activity.getResources().getDisplayMetrics().density);text.setPadding(pad,pad,pad,pad);
        android.widget.ScrollView scroll=new android.widget.ScrollView(activity);scroll.addView(text);
        new Kids.Builder(activity).setTitle("Online-Diagnose").setView(scroll).setPositiveButton("Zurück",null)
            .setNeutralButton("Bericht kopieren",(d,n)->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);clipboard.setPrimaryClip(android.content.ClipData.newPlainText("meiCraft Online-Diagnose",report));activity.toast("Diagnosebericht kopiert.");})
            .setOnDismissListener(d->activity.resumePlay()).show();
    }
    void confirmDelete(OnlineSession current){
        if(current==null||session!=current||!current.owner()||activity.busy)return;
        activity.paused=true;activity.game.clearInput();
        AlertDialog confirmation=new Kids.Builder(activity).setTitle("Online-Welt löschen?").setMessage("\""+current.name+"\" für alle Spieler dauerhaft löschen? Alle Bauten und Vorräte dieser Welt werden entfernt. Das kann nicht rückgängig gemacht werden.")
            .setPositiveButton("Dauerhaft löschen",(d,n)->activity.handler.post(()->deleteWorld(current)))
            .setNegativeButton("Abbrechen",(d,n)->{if(current.deletionOnly)leave();else activity.resumePlay();}).setOnCancelListener(d->{if(current.deletionOnly)leave();else activity.resumePlay();}).show();activity.kids.guard(confirmation);
    }
    void deleteWorld(OnlineSession current){
        if(session!=current||!current.owner()||activity.busy)return;
        activity.busy=true;activity.paused=true;
        progress=new Kids.Builder(activity).setTitle("Online-Welt wird gelöscht").setMessage("Bauten und Vorräte entfernen …").setCancelable(false).show();
        current.deleteWorld(()->{
            try{android.content.SharedPreferences prefs=activity.getSharedPreferences("online-worlds",0);JSONObject saved=new JSONObject(prefs.getString("worlds","{}"));saved.remove(current.invitation.id);prefs.edit().putString("worlds",saved.toString()).apply();}catch(JSONException ignored){/* A stale recent entry cannot restore deleted cloud data. */}
            leave();activity.toast("Online-Welt gelöscht.");
        },message->{dismissProgress();activity.busy=false;
            new Kids.Builder(activity).setTitle("Löschen unterbrochen").setMessage(message).setPositiveButton("Erneut versuchen",(d,n)->activity.handler.post(()->deleteWorld(current))).setNegativeButton("Zurück",(d,n)->leave()).setOnCancelListener(d->leave()).show();
        });
    }
    String[] workbenchRows(){
        Story p=session.inventory;
        return new String[]{p.title()+" · "+p.goal(),"4 Bretter · 1 Holz ("+p.inventory[9]+")","4 Ziegel · 4 Erde + 1 Stein ("+p.inventory[7]+")","2 Glas · 2 Sand + 1 Holz ("+p.inventory[8]+")","1 Eisenbarren · 1 Erz + 1 Holz ("+p.iron+")","1 Eisenblock · 9 Barren ("+p.inventory[14]+")","4 Grasblöcke · 4 Erde + 1 Laub","Eimer · bereits verfügbar, wiederverwendbar","Lavaeimer · Leuchtstein + 4 Stein + 2 Holz","1 Kohleblock · 2 Holz im Ofen","1 Kristall · 1 Leuchtstein + 1 Glas"};
    }
    void refreshWorkbench(){if(session!=null&&workbenchDialog!=null&&workbenchDialog.isShowing()){workbenchAdapter.setNotifyOnChange(false);workbenchAdapter.clear();workbenchAdapter.addAll(workbenchRows());workbenchAdapter.notifyDataSetChanged();}}
    void workbench(){
        OnlineSession current=session;if(current==null||activity.busy)return;activity.paused=true;activity.game.clearInput();
        workbenchAdapter=new Kids.Rows(activity,new ArrayList<>(Arrays.asList(workbenchRows())));
        workbenchDialog=new Kids.Builder(activity).setTitle("Werkbank · "+Story.TOOLS[current.inventory.tool()]).setAdapter(workbenchAdapter,null).setNegativeButton("Weiterbauen",null).setOnDismissListener(d->{workbenchDialog=null;activity.resumePlay();}).create();workbenchDialog.show();
        workbenchDialog.getListView().setOnItemClickListener((parent,view,index,id)->{
            if(index==7){activity.toast("Der Eimer ist bereits verfügbar. Wasser oder Lava mit − aufnehmen und mit + ausgießen.");return;}
            if(index==0){Story p=current.inventory;new Kids.Builder(activity).setTitle(p.title()).setMessage(p.detail()).setPositiveButton(p.onlineTools?"Verstanden":p.ready()?"Auftrag abschließen":"Weiter sammeln",(d,n)->{if(p.ready())current.progressAction(-1);}).setNegativeButton("Zurück",null).show();}
            else current.progressAction(index>=8?index:index-1);
        });
    }
    void players(){
        activity.paused=true;activity.game.clearInput();
        OnlineSession current=session;if(current==null)return;
        List<OnlineSession.Player> list=new ArrayList<>(current.players);String[] names=new String[list.size()];for(int i=0;i<names.length;i++){OnlineSession.Player p=list.get(i);names[i]=p.name+(p.uid.equals(current.owner)?" · Besitzer":"")+(activity.game.hints()?" · "+(int)(p.sector%current.side*World.W+p.x)+" / "+(int)(p.sector/current.side*World.D+p.z):"");}
        AlertDialog.Builder dialog=new Kids.Builder(activity).setTitle("Mitspieler · "+(current.healthy?"verbunden":"Verbindung unterbrochen")).setItems(names,(d,n)->{
            OnlineSession.Player player=list.get(n);if(current.owner()&&!player.uid.equals(current.owner))new Kids.Builder(activity).setTitle(player.name+" entfernen?").setMessage("Diese anonyme Geräte-ID bleibt auch mit der bisherigen Einladung gesperrt.").setPositiveButton("Entfernen",(dd,nn)->current.ban(player.uid)).setNegativeButton("Abbrechen",null).show();
        }).setNegativeButton("Zurück",null).setOnDismissListener(d->activity.resumePlay());
        if(current.owner())dialog.setPositiveButton("Einladungs-QR",(d,n)->activity.handler.post(this::showInvite));dialog.show();
    }
    void showInvite(){
        OnlineSession current=session;if(current==null||!current.owner())return;
        try{BitMatrix matrix=QrCodec.encode(current.invitation.encode());int scale=6,side=matrix.getWidth()*scale;int[] pixels=new int[side*side];for(int y=0;y<side;y++)for(int x=0;x<side;x++)pixels[y*side+x]=matrix.get(x/scale,y/scale)?Color.BLACK:Color.WHITE;
            ImageView image=new ImageView(activity);image.setImageBitmap(Bitmap.createBitmap(pixels,side,side,Bitmap.Config.ARGB_8888));image.setAdjustViewBounds(true);image.setBackgroundColor(Color.WHITE);image.setContentDescription("Einladungs-QR für die Online-Welt");
            new Kids.Builder(activity).setTitle("Zur Welt einladen").setView(image).setMessage("Auf dem anderen Gerät: Gemeinsam bauen → Beitreten / Öffnen → Einladungs-QR scannen.").setPositiveButton("Fertig",null).setNeutralButton("Text kopieren",(d,n)->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);clipboard.setPrimaryClip(android.content.ClipData.newPlainText("meiCraft-Einladung",current.invitation.encode()));activity.toast("Einladung kopiert");}).setOnDismissListener(d->activity.resumePlay()).show();
        }catch(Exception e){activity.toast("Einladungs-QR konnte nicht angezeigt werden.");}
    }
}
