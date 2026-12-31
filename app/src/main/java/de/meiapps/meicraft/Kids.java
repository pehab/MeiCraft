package de.meiapps.meicraft;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Shared touch, picture and local speech controls for menus and game dialogs. */
final class Kids {
    final MainActivity a;
    final Pictures art;
    private TextToSpeech engine;
    private boolean ready,closed;
    boolean foreground;
    private String pending;
    volatile boolean automatic;
    private String last="";
    private long lastTime;
    Kids(MainActivity activity){
        a=activity;art=new Pictures(a);
        automatic=a.getSharedPreferences("play-settings",0).getBoolean("readHints",false);
    }
    int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    void toggle(){
        automatic=!automatic;
        a.getSharedPreferences("play-settings",0).edit().putBoolean("readHints",automatic).apply();
        if(!automatic)stop();
        last="";
        a.game.message(automatic?"Automatisches Vorlesen an":"Automatisches Vorlesen aus");
    }
    void hint(String s){
        if(!automatic||s==null||s.isEmpty())return;
        long ticket=cancelled;
        a.handler.post(()->{
            if(ticket!=cancelled)return;
            long now=android.os.SystemClock.elapsedRealtime();
            if(!automatic||closed||!foreground||s.equals(last)&&now-lastTime<5000)return;
            lastTime=now;last=s;say(s);
        });
    }
    PopupWindow stopButton;
    private long serial;
    private volatile long cancelled;
    private boolean reading;
    private java.lang.ref.WeakReference<View> host=new java.lang.ref.WeakReference<>(null);
    void watch(View v){
        View root=v.getRootView();
        if(root==host.get())return;
        host=new java.lang.ref.WeakReference<>(root);
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View view){}
            public void onViewDetachedFromWindow(View view){
                view.removeOnAttachStateChangeListener(this);
                if(host.get()==view){host.clear();hideStop();if(reading)a.handler.post(Kids.this::showStop);}
            }
        });
        if(reading){hideStop();showStop();}
    }
    void hideStop(){
        if(stopButton!=null){stopButton.dismiss();stopButton=null;}
    }
    void showStop(){
        if(!reading||stopButton!=null||closed||!foreground)return;
        View anchor=host.get();
        if(anchor==null||!anchor.isAttachedToWindow())anchor=a.getWindow().getDecorView();
        if(!anchor.isAttachedToWindow())return;
        ImageButton b=new ImageButton(a);
        b.setImageDrawable(art.icon("stopSpeech",36));
        b.setBackgroundColor(0xffad2636);
        b.setContentDescription("Vorlesen stoppen");
        b.setOnClickListener(v->stop());
        stopButton=new PopupWindow(b,dp(54),dp(54),false);
        try{stopButton.showAtLocation(anchor,Gravity.TOP|Gravity.CENTER_HORIZONTAL,0,dp(4));}
        catch(WindowManager.BadTokenException e){stopButton=null;}
    }
    void stop(){
        cancelled++;serial++;pending=null;reading=false;hideStop();
        if(engine!=null)engine.stop();
    }
    private void finished(String id){
        a.handler.post(()->{
            if(Long.toString(serial).equals(id)){reading=false;hideStop();}
        });
    }
    void close(){closed=true;stop();if(engine!=null)engine.shutdown();engine=null;}
    private void unavailable(){
        boolean notify=reading&&foreground;
        ready=false;stop();
        if(engine!=null){engine.shutdown();engine=null;}
        if(notify)Toast.makeText(a,"Bitte in Android eine deutsche Offline-Stimme für die Sprachausgabe installieren.",Toast.LENGTH_LONG).show();
    }
    void beginReading(){serial++;reading=true;showStop();}
    boolean canStop(){return reading&&stopButton!=null&&stopButton.isShowing();}
    // Only explicit requests (speaker, long press, read-aloud cards) bypass readHints.
    void say(String words){
        if(closed||!foreground||words==null||words.isEmpty())return;
        beginReading();
        pending=words.replace(" · ",". ").replace("→"," ").replace("↑"," ").replace("↓"," ");
        if(ready){play();return;}
        if(engine!=null)return;
        try{
            engine=new TextToSpeech(a.getApplicationContext(),result->a.handler.post(()->{
                if(closed||engine==null)return;
                try{
                    if(result!=TextToSpeech.SUCCESS){unavailable();return;}
                    Set<Voice> voices=engine.getVoices();
                    Voice chosen=null;
                    if(voices!=null)for(Voice v:voices){
                        if(v.isNetworkConnectionRequired()||!"de".equals(v.getLocale().getLanguage())||
                            v.getFeatures()!=null&&v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))continue;
                        if(chosen==null||v.getLocale().equals(Locale.GERMANY)){chosen=v;if(v.getLocale().equals(Locale.GERMANY))break;}
                    }
                    if(chosen==null||engine.setVoice(chosen)!=TextToSpeech.SUCCESS){unavailable();return;}
                    engine.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener(){
                        @Override public void onStart(String id){}
                        @Override public void onDone(String id){finished(id);}
                        // Android still requires the original abstract callback alongside the overload.
                        @SuppressWarnings("deprecation")
                        @Override public void onError(String id){finished(id);}
                        @Override public void onError(String id,int code){finished(id);}
                        @Override public void onStop(String id,boolean interrupted){finished(id);}
                    });
                    engine.setSpeechRate(.9f);ready=true;play();
                }catch(RuntimeException ex){unavailable();}
            }));
        }catch(RuntimeException ex){unavailable();}
    }
    private void play(){
        String s=pending;pending=null;
        if(s!=null&&engine.speak(s,TextToSpeech.QUEUE_FLUSH,null,Long.toString(serial))!=TextToSpeech.SUCCESS)unavailable();
    }
    void listen(View v,String words){
        v.setOnLongClickListener(view->{watch(view);say(words);return true;});
    }
    void icon(TextView v,String key,int size){
        v.setCompoundDrawablesRelative(art.icon(key,size),null,null,null);
        v.setCompoundDrawablePadding(dp(7));
    }
    ImageButton action(String key,String caption,Runnable task){
        ImageButton b=new ImageButton(a);
        b.setImageDrawable(art.icon(key,32));b.setContentDescription(caption);
        b.setBackground(a.game.book.panel(0xff204d52,12));b.setPadding(dp(6),dp(6),dp(6),dp(6));
        b.setOnClickListener(v->task.run());listen(b,caption);return b;
    }
    static final String[] WORLDS={"Wolkenburg","Dracheninsel","Sonnenhafen","Abenteuerland","Zauberwald","Bunte Berge","Schatzinsel","Regenbogenland","Seestern","Kletterwald"};
    static final String[] PETS={"Kiwi","Flocke","Keks","Sterni","Luna","Krümel","Balu","Fips","Pepper","Wölkchen","Tapsi","Blitz"};
    static final String[] PLACES={"Zuhause","Zoo","Hafen","Baumhaus","Schatz","Bahnhof","Höhle","Burg","Spielplatz","Oase","Treffpunkt"};
    static final String[] PLAYERS={"Fuchs","Bär","Panda","Otter","Tiger","Drache","Adler","Falke"};
    LinearLayout dice(EditText input,String[] names,boolean fill){
        LinearLayout row=a.game.book.line(true);
        if(fill&&input.length()==0)input.setText(names[new Random().nextInt(names.length)]);
        row.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        ImageButton die=action("die","Anderen Namen würfeln",()->{
            int i=Arrays.asList(names).indexOf(input.getText().toString());
            String next=names[(i+1)%names.length];
            input.setText(next);input.selectAll();hint(next);
        });
        row.addView(die,dp(48),dp(48));
        return row;
    }
    void addDice(LinearLayout form,EditText input,String[] names,boolean fill){
        int index=form.indexOfChild(input);form.removeView(input);form.addView(dice(input,names,fill),index);
    }
    final class Landscape extends LinearLayout {
        int selected;
        final String[] names={"Gemischt","Wasserwelt","Wüste","Bergwelt"};
        Landscape(){
            super(a);setOrientation(HORIZONTAL);
            for(int i=0;i<4;i++){
                final int n=i;
                TextView t=a.game.book.text(names[i],12,Color.WHITE);
                t.setGravity(Gravity.CENTER);t.setPadding(0,dp(4),0,dp(6));
                t.setCompoundDrawables(null,art.icon("land"+i,52),null,null);
                t.setOnClickListener(v->{pick(n);hint(names[n]);});listen(t,names[i]);
                addView(t,new LinearLayout.LayoutParams(0,-1,1));
            }
            pick(0);
        }
        void pick(int n){
            selected=n;
            for(int i=0;i<4;i++){
                TextView t=(TextView)getChildAt(i);
                t.setSelected(i==n);t.setTextColor(i==n?Pictures.INK:Color.WHITE);
                t.setBackground(a.game.book.panel(i==n?Pictures.GOLD:0xff25444a,9));
                t.setTypeface(i==n?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
            }
        }
        int getSelectedItemPosition(){return selected;}
    }
    static final class Builder extends AlertDialog.Builder {
        final MainActivity host;
        Builder(MainActivity a){super(a);host=a;}
        @Override public AlertDialog.Builder setItems(CharSequence[] items,DialogInterface.OnClickListener choose){
            ArrayList<String> labels=new ArrayList<>();
            for(CharSequence item:items)labels.add(item.toString());
            return setAdapter(new Rows(host,labels),choose);
        }
        @Override public AlertDialog create(){
            AlertDialog d=super.create();
            d.setOnShowListener(x->host.kids.decorate(d));return d;
        }
    }
    static final class Rows extends ArrayAdapter<String>{
        final Kids k;
        Rows(MainActivity a,List<String> items){super(a,android.R.layout.simple_list_item_1,items);k=a.kids;}
        @Override public View getView(int position,View convert,ViewGroup parent){
            TextView t=(TextView)super.getView(position,convert,parent);
            String label=String.valueOf(getItem(position)),key=Pictures.key(label);
            for(int i=1;i<World.NAMES.length;i++)if(label.startsWith("1 "+World.NAMES[i]+" ")||label.startsWith("4 "+World.NAMES[i]+" ")||label.startsWith("2 "+World.NAMES[i]+" "))key="block"+i;
            k.icon(t,key,34);t.setMinHeight(k.dp(56));t.setTextSize(16);return t;
        }
    }
    void decorate(AlertDialog d){
        if(d.getWindow()!=null)watch(d.getWindow().getDecorView());
        ListView list=d.getListView();
        if(list!=null)list.setOnItemLongClickListener((parent,v,i,id)->{
            Object label=parent.getItemAtPosition(i);if(label!=null)say(label.toString());return true;
        });
        TextView message=d.findViewById(android.R.id.message);
        if(message!=null){icon(message,"sound",27);listen(message,message.getText().toString());message.setOnClickListener(v->say(message.getText().toString()));}
        for(int id:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){
            Button b=d.getButton(id);if(b==null||b.getVisibility()!=View.VISIBLE)continue;
            String words=b.getText().toString(),key=Pictures.key(words);
            if(key.equals("star"))key=id==AlertDialog.BUTTON_NEGATIVE?"back":"yes";
            icon(b,key,23);listen(b,words);b.setAllCaps(false);
            if(key.equals("bin")||key.equals("cancel"))b.setTextColor(0xffff9285);
            else if(key.equals("yes")||key.equals("play"))b.setTextColor(0xff9ee790);
        }
    }
    void guard(AlertDialog d){
        Button b=d.getButton(AlertDialog.BUTTON_POSITIVE);
        CharSequence title=b.getText();b.setEnabled(false);
        Runnable countdown=new Runnable(){
            int left=3;
            @Override public void run(){
                if(!d.isShowing())return;
                if(left==0){b.setText(title);b.setEnabled(true);listen(b,title.toString());return;}
                b.setText(String.format(Locale.GERMANY,"%s (%d)",title,left--));b.postDelayed(this,1000);
            }
        };
        countdown.run();
    }
}
