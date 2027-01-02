package de.meiapps.meicraft;

import android.app.*;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import static de.meiapps.meicraft.Discovery.*;

/** Device-local personal collections across worlds. No world or inventory writes. */
final class DiscoveryBook {
    static final int PAPER=0xfffff5db,INK=0xff173e42,GREEN=0xff186c61,GOLD=0xffffd66f;
    final GameView game;
    final MainActivity a;
    final SharedPreferences prefs;
    volatile long bits;
    volatile int treasures;
    private World observedMoon;
    private Moon.Site[] sites;
    private int moonMask;
    int lunarFinds(){return prefs.getInt("moon"+slot,0)&15;}
    private void visit(World w){
        if(observedMoon!=w){
            observedMoon=w;sites=w.moonSites();moonMask=lunarFinds();
        }
        if(moonMask==15)return;
        for(Moon.Site site:sites)if(site!=null&&(moonMask&(1<<site.kind))==0&&site.inside(w)){
            moonMask|=1<<site.kind;
            prefs.edit().putInt("moon"+slot,moonMask).apply();
            game.message("Im Entdeckerbuch · "+Moon.FINDS[site.kind]);
        }
    }
    int slot;
    long lastNotice;
    DiscoveryBook(GameView g){
        game=g;a=g.activity;
        prefs=a.getSharedPreferences("discovery-books",0);
        slot=prefs.getInt("active",0);
        bits=prefs.getLong("found"+slot,0);
        treasures=prefs.getInt("treasures"+slot,0)&63;
    }
    void reward(int kind){
        treasures|=1<<kind;
        prefs.edit().putInt("treasures"+slot,treasures).apply();
    }
    String profile(int i){return prefs.getString("name"+i,"Buch "+(i+1));}
    String summary(){return profile(slot)+"  ·  "+Long.bitCount(bits)+" von "+END+" entdeckt";}
    void observe(World w,float dt,int[] hit){
        if(w.moon)visit(w);else observedMoon=null;
        Wildlife.Animal animal=w.wildlife.target(w);
        int block=hit==null?0:w.get(hit[0],hit[1],hit[2]);
        Garden.Plot plant=block==0||w.garden.plots.isEmpty()?null:w.garden.plots.get(w.idx(hit[0],hit[1],hit[2]));
        int item=block==0||w.home.all.isEmpty()?-1:furnishing(w.home.all.get(w.idx(hit[0],hit[1],hit[2])));
        w.discovery.look(animal!=null?Habitats.entry(animal.kind):item>=0?item:plant!=null&&plant.valid(w)?GARDEN+plant.kind:block>0?MATERIALS+block-1:-1,dt);
        long found=w.discovery.take();
        if((found&~bits)!=0)collect(found);
    }
    synchronized void collect(long additions){
        long fresh=additions&~bits;
        if(fresh==0)return;
        long before=bits;
        bits|=fresh;
        prefs.edit().putLong("found"+slot,bits).apply();
        int i=63-Long.numberOfLeadingZeros(fresh);
        String note=(i>=RECIPES&&i<EXTRA?"Rezept gefunden · ":"Neu im Buch · ")+title(i);
        for(int j=0;j<MEDALS.length;j++)if(won(bits,j)&&!won(before,j))note="★ "+MEDALS[j]+" · "+title(i);
        long now=System.currentTimeMillis();
        if(game.statusUntil<=now&&now-lastNotice>2500){lastNotice=now;game.message(note);}
    }
    int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    GradientDrawable panel(int color,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(radius));return bg;
    }
    LinearLayout line(boolean horizontal){
        LinearLayout l=new LinearLayout(a);
        l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        if(horizontal)l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    TextView text(String value,int size,int color){
        TextView t=new TextView(a);t.setText(value);t.setTextColor(color);t.setTextSize(size);
        if(size>=16)t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    TextView button(String value,int color,int ink,Runnable action){
        TextView b=text(value,15,ink);b.setGravity(Gravity.CENTER);b.setPadding(dp(13),dp(6),dp(13),dp(6));
        b.setMinHeight(dp(46));b.setTypeface(Typeface.DEFAULT_BOLD);b.setBackground(panel(color,12));
        a.kids.listen(b,value);b.setFocusable(true);b.setOnClickListener(v->action.run());return b;
    }
    void open(){
        a.paused=true;game.clearInput();
        new Reader().show();
    }
    final class Reader {
        final Dialog dialog=new Dialog(a,android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        final LinearLayout root=line(false),bar=line(true),tabs=line(true),list=line(false);
        final ScrollView scroll=new ScrollView(a);
        int page;
        void show(){
            root.setBackgroundColor(PAPER);
            if(android.os.Build.VERSION.SDK_INT>=30){
                root.setOnApplyWindowInsetsListener((v,insets)->{
                    Insets edges=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                    v.setPadding(edges.left,edges.top,edges.right,edges.bottom);
                    return insets;
                });
            }else root.setFitsSystemWindows(true);
            bar.setBackgroundColor(INK);bar.setPadding(dp(12),dp(6),dp(12),dp(6));
            root.addView(bar);
            HorizontalScrollView nav=new HorizontalScrollView(a);
            nav.addView(tabs);tabs.setPadding(dp(8),dp(6),dp(8),dp(6));root.addView(nav);
            list.setPadding(dp(10),0,dp(10),dp(12));scroll.addView(list);
            root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            dialog.setContentView(root);dialog.setOnDismissListener(d->a.resumePlay());
            refresh();dialog.show();
        }
        void refresh(){
            bar.removeAllViews();tabs.removeAllViews();list.removeAllViews();
            LinearLayout heading=line(false);
            heading.addView(text("Entdeckerbuch",19,GOLD));heading.addView(text(summary(),13,Color.WHITE));
            bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
            bar.addView(a.kids.action("sound","Vorlesen",()->a.kids.say("Tippe auf ein Bild. Dann lese ich dir den Hinweis vor.")),dp(48),dp(48));
            bar.addView(button("Wechseln",GREEN,Color.WHITE,this::profiles));
            bar.addView(button("Zurück",INK,Color.WHITE,dialog::dismiss));
            int medals=0;
            for(int i=0;i<MEDALS.length;i++)if(won(bits,i))medals++;
            for(int i=0;i<7;i++){
                final int tab=i;
                String label=i==6?"Abzeichen  "+medals+"/"+MEDALS.length:GROUP[i]+"  "+count(bits,i)+"/"+(FIRST[i+1]-FIRST[i]);
                tabs.addView(button(label,i==page?GREEN:PAPER,i==page?Color.WHITE:INK,()->{page=tab;refresh();}));
            }
            tabs.addView(button("Schätze  "+Integer.bitCount(treasures)+"/6",PAPER,INK,()->{
                dialog.dismiss();a.handler.post(()->new TreasureHunt(game).collection());
            }));
            tabs.addView(button("Mondfunde  "+Integer.bitCount(lunarFinds())+"/4",PAPER,INK,()->{
                dialog.dismiss();a.handler.post(()->new TreasureHunt(game).moonCollection());
            }));
            String[] tips={"Schau ein Tier aus der Nähe kurz an. Auch Haustiere zählen.",
                "Halte das Fadenkreuz kurz auf einen Block in der Welt.",
                "Bleib beim Experiment in der Nähe. Entdeckte Rezepte kannst du hier nachlesen.",
                "Sammle in allen Welten mit demselben Buch. Entdeckte Arten findest du in „Mein Zoo“.",
                "Schau auf den Boden einer Pflanze oder auf ein veredeltes Holz.",
                "Entdecke Möbel, indem du auf ihren Boden schaust.",
                "Deine Abzeichen gehören zu diesem Buch und zählen über alle Welten hinweg."};
            TextView tip=text(tips[page],15,GREEN);tip.setPadding(dp(6),0,dp(6),dp(10));list.addView(tip);
            int cols=a.getResources().getConfiguration().screenWidthDp>=700?2:1;
            int first=page==6?0:FIRST[page],end=page==6?MEDALS.length:FIRST[page+1];
            LinearLayout row=null;
            for(int i=first;i<end;i++){
                if((i-first)%cols==0){row=line(true);list.addView(row);}
                boolean badge=page==6,known=badge?won(bits,i):(bits&bit(i))!=0;
                String name=badge?MEDALS[i]:known?title(i):"Unbekannt";
                String info=badge?(known?"Geschafft!  ":"")+GOALS[i]:!known?hint(i):page==2?HOW[i-RECIPES]:
                    (page==3||page==4||page==5)?hint(i):page==0?new String[]{"Auf Wiesen","Auf Wiesen","Am Wasser","Selten auf Wiesen","Sehr selten auf Wiesen"}[i]:"Im Buch gesammelt";
                LinearLayout card=line(true);
                card.setPadding(dp(10),dp(10),dp(12),dp(10));card.setMinimumHeight(dp(88));
                card.setBackground(panel(known?0xffffffff:0xffe6e5d7,15));
                if(page==5&&known){
                    ImageView furniture=new ImageView(a);
                    furniture.setImageDrawable(a.kids.art.icon("room"+ROOM[i-HOME],54));
                    card.addView(furniture,dp(58),dp(58));
                }else if(page==4&&known){
                    ImageView plant=new ImageView(a);
                    plant.setImageDrawable(a.kids.art.icon("garden"+(i-GARDEN),54));
                    card.addView(plant,dp(58),dp(58));
                }else if(!badge&&known&&(page==0||page==3)){
                    ImageView animal=new ImageView(a);
                    animal.setImageDrawable(a.kids.art.icon("animal"+(page==0?i:i-EXTRA+Habitats.FISH),54));
                    card.addView(animal,dp(58),dp(58));
                }else card.addView(new Stamp(i,known,badge),dp(58),dp(58));
                String spoken=name+". "+info;
                card.setOnClickListener(v->a.kids.say(spoken));a.kids.listen(card,spoken);
                LinearLayout words=line(false);words.setPadding(dp(12),0,0,0);
                words.addView(text(name,17,known?GREEN:INK));words.addView(text(info,14,INK));
                card.addView(words,new LinearLayout.LayoutParams(0,-2,1));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
                lp.setMargins(dp(4),dp(4),dp(4),dp(4));row.addView(card,lp);
                if(cols==2&&i==end-1&&(i-first)%2==0)row.addView(new Space(a),new LinearLayout.LayoutParams(0,1,1));
            }
            scroll.scrollTo(0,0);
        }
        void profiles(){
            String[] names=new String[4];
            for(int i=0;i<4;i++)names[i]=profile(i)+"  ·  "+Long.bitCount(prefs.getLong("found"+i,0))+"/"+END;
            new Kids.Builder(a).setTitle("Wessen Buch?").setSingleChoiceItems(names,slot,(d,i)->{
                d.dismiss();
                synchronized(game.world){
                    game.world.discovery.take();game.world.discovery.look(-1,0);
                    slot=i;observedMoon=null;treasures=prefs.getInt("treasures"+slot,0)&63;bits=prefs.getLong("found"+i,0);prefs.edit().putInt("active",i).apply();
                }
                refresh();
            }).setNegativeButton("Zurück",null).setPositiveButton("Mein Buch benennen",(d,i)->rename()).show();
        }
        void rename(){
            EditText field=new EditText(a);field.setSingleLine(true);field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
            field.setText(profile(slot));field.selectAll();
            new Kids.Builder(a).setTitle("Name auf dem Buch").setView(a.kids.dice(field,Kids.PLAYERS,false))
                .setPositiveButton("Speichern",(d,i)->{
                    String name=field.getText().toString().trim();
                    if(!name.isEmpty()){prefs.edit().putString("name"+slot,name).apply();refresh();}
                }).setNegativeButton("Abbrechen",null).show();
        }
    }
    final class Stamp extends View {
        final int item;final boolean found,badge;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Picture drawing=new Picture();
        Stamp(int i,boolean known,boolean medal){
            super(a);item=i;found=known;badge=medal;
            illustrate(drawing.beginRecording(64,64));
            drawing.endRecording();
        }
        void rect(Canvas c,int color,int x,int y,int w,int h){
            p.setColor(found?color:0xff52686a);c.drawRect(x,y,x+w,y+h,p);
        }
        void face(Canvas c,int color,float... points){
            Path path=new Path();path.moveTo(points[0],points[1]);
            for(int i=2;i<points.length;i+=2)path.lineTo(points[i],points[i+1]);
            path.close();p.setColor(found?color:0xff52686a);c.drawPath(path,p);
        }
        @Override protected void onDraw(Canvas c){
            int save=c.save();
            c.scale(getWidth()/64f,getHeight()/64f);
            drawing.draw(c);
            c.restoreToCount(save);
        }
        void illustrate(Canvas c){
            p.setColor(found?0xffd5f1e7:0xffced7cf);c.drawCircle(32,32,31,p);
            if(badge){
                rect(c,0xffdb6552,20,27,24,28);
                p.setColor(found?0xffedb539:0xff52686a);c.drawCircle(32,27,19,p);
                if(found){p.setColor(INK);p.setTextSize(25);p.setTextAlign(Paint.Align.CENTER);c.drawText("★",32,36,p);}
            }else if(item>=HOME){
                rect(c,GREEN,12,28,40,9);rect(c,GREEN,15,37,5,14);rect(c,GREEN,44,37,5,14);
            }else if(item>=GARDEN){
                rect(c,GREEN,29,20,6,36);rect(c,GREEN,15,28,15,9);rect(c,GREEN,33,23,16,10);
            }else if(item>=EXTRA){
                int kind=item-EXTRA+Habitats.FISH;
                int coat=new int[]{0xffff9635,0xff4791d4,0xff6fae39,0xff538a53,0xffffce4d,0xff4dc8e6,0xfffcf4ff,0xffca8745,0xffffffff,0xff78c838}[item-EXTRA];
                if(kind==Habitats.FISH)face(c,coat,7,17,7,47,24,32);
                if(kind==Habitats.UNICORN)face(c,0xffffbf2f,26,22,32,1,38,22);
                if(kind==Habitats.FOX||kind==Habitats.CAMEL||kind==Habitats.UNICORN){
                    face(c,coat,14,25,11,7,29,21);face(c,coat,50,25,53,7,35,21);
                }
                if(kind==Habitats.FIREFLY||kind==Habitats.BIRD)rect(c,0xff99dbce,5,21,54,15);
                if(kind==Habitats.FROG||kind==Habitats.RAIN_FROG||kind==Habitats.CHAMELEON){
                    rect(c,coat,16,13,12,12);rect(c,coat,36,13,12,12);
                }
                rect(c,coat,15,20,34,27);
                rect(c,INK,21,26,5,6);rect(c,INK,38,26,5,6);
                rect(c,kind==Habitats.BIRD?0xffffa534:INK,27,37,10,4);
            }else if(item<MATERIALS){
                int coat=new int[]{0xfff8f6e8,0xffc88859,0xff439974,0xffb87540,0xff8a94a0}[item];
                if(item==1){rect(c,coat,16,6,9,22);rect(c,coat,39,6,9,22);}
                if(item==4){face(c,coat,13,28,13,9,31,24);face(c,coat,51,28,51,9,33,24);}
                if(item==0||item==3)for(int x:new int[]{7,46})rect(c,0xff76503d,x,20,11,item==3?24:11);
                rect(c,coat,14,19,36,32);
                rect(c,INK,20,28,5,6);rect(c,INK,39,28,5,6);
                rect(c,item==2?0xffffaf39:0xfff6d2b0,item==2?15:23,37,item==2?34:18,10);
                if(item!=2)rect(c,INK,29,37,6,5);
            }else if(item<RECIPES){
                int color=GameView.COLORS[item-MATERIALS+1];
                face(c,color,32,8,54,20,32,32,10,20);
                face(c,color,10,20,32,32,32,56,10,44);
                face(c,color,32,32,54,20,54,44,32,56);
                if(found){face(c,0x55ffffff,32,8,54,20,32,32,10,20);face(c,0x44000000,32,32,54,20,54,44,32,56);}
            }else{
                rect(c,INK,22,10,20,5);rect(c,INK,26,15,12,16);
                face(c,INK,26,25,38,25,53,49,49,54,15,54,11,49);
                face(c,GameView.COLORS[TO[item-RECIPES]],23,35,41,35,49,49,15,49);
            }
            if(!found){p.setColor(Color.WHITE);p.setTextSize(23);p.setTextAlign(Paint.Align.CENTER);c.drawText("?",32,42,p);}
        }
    }
}
