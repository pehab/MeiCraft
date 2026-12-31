package de.meiapps.meicraft;

import android.app.*;
import android.content.SharedPreferences;
import android.graphics.*;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import static de.meiapps.meicraft.DiscoveryBook.*;

final class WorldMap {
    final GameView g;
    final DiscoveryBook ui;
    final MainActivity a;
    final SharedPreferences prefs;
    volatile Point goal;
    WorldMap(GameView game){
        g=game;ui=g.book;a=g.activity;prefs=a.getSharedPreferences("map-pins",0);
    }
    String worldKey(World w,OnlineSession s){
        return s==null?"local-"+(a.active==null?w.seed:a.active.id)+"-"+w.seed:"online-"+s.invitation.id;
    }
    String scope(World w,OnlineSession s){return ui.slot+":"+worldKey(w,s);}
    Atlas.Pin home(World w,OnlineSession s){
        String data=prefs.getString("home:"+scope(w,s),null);
        if(data==null)return null;
        try{return Atlas.Pin.decode(data,w.width);}catch(java.io.IOException bad){return null;}
    }
    final class Point {
        final String name,symbol;
        final int color,profile=ui.slot;
        float x,z;
        int pet=-1,cell=-1,resident=-1;
        String player;
        boolean rainbow;
        Atlas.Pin pin;
        Point(String name,String symbol,int color,float x,float z){
            this.name=name;this.symbol=symbol;this.color=color;this.x=x;this.z=z;
        }
        boolean locate(World w,OnlineSession s){
            if(profile!=ui.slot)return false;
            if(resident>=0){
                if(w.village==null)return false;
                Village.Person p=w.village.people[resident];
                x=p.visible?p.x:w.village.x+.5f;
                z=p.visible?p.z:w.village.z+.5f;
            }
            if(player!=null){
                if(!g.hints()||s==null)return false;
                for(OnlineSession.Player p:s.players)if(player.equals(p.uid)){
                    x=p.sector%s.side*96+p.x;z=p.sector/s.side*96+p.z;return true;
                }
                return false;
            }
            if(pet>=0){
                Pets.Pet p=w.pets.all.get(pet);
                if(p==null||p.owner!=w.pets.local)return false;
                x=p.px;z=p.pz;
            }
            if(rainbow){
                Wildlife.Animal bow=w.wildlife.bow;
                if(bow==null)return false;
                x=bow.x+.5f;z=bow.z+.5f;
            }
            if(cell>=0){
                Atlas.Pin current=w.atlas.shared.get(cell);
                if(current==null||current.owner!=pin.owner||current.x!=pin.x||current.z!=pin.z)return false;
            }
            return true;
        }
        String distance(World w){
            double dx=x-w.x,dz=z-w.z;
            int n=(int)Math.round(Math.hypot(dx,dz));
            return n<2?"✓ Am Ziel":Atlas.arrow(dx,dz,w.yaw)+" "+n+" m";
        }
    }
    String route(World w,OnlineSession s){
        Point p=goal;
        if(p==null)return null;
        if(!p.locate(w,s)){goal=null;return null;}
        return p.distance(w)+"  ·  "+p.name;
    }
    void open(){
        a.paused=true;g.clearInput();
        new Sheet().show();
    }
    int dp(int n){return ui.dp(n);}
    final class Sheet {
        final World w=g.world;
        final OnlineSession s=w.online&&a.online!=null?a.online.session:null;
        final String key=scope(w,s);
        final Set<String> personal=new HashSet<>(prefs.getStringSet(key,java.util.Collections.emptySet()));
        final Dialog dialog=new Dialog(a,android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        final ArrayList<Point> points=new ArrayList<>();
        final Chart chart=new Chart();
        void add(Atlas.Pin pin,int cell){
            Point p=new Point(pin.name,Atlas.ICONS[pin.icon],Atlas.COLORS[pin.color],pin.x+.5f,pin.z+.5f);
            p.pin=pin;p.cell=cell;points.add(p);
        }
        void refresh(){
            points.clear();
            Atlas.Pin base=home(w,s);
            if(base!=null)points.add(new Point(base.name,"⌂",Atlas.COLORS[2],base.x+.5f,base.z+.5f));
            synchronized(w){
                if(w.adventure!=null)for(Adventure.Site place:w.adventure.sites){
                    boolean done=(ui.treasures&(1<<place.kind))!=0;
                    points.add(new Point(Adventure.NAMES[place.kind],done?"★":"✕",done?0xffabeb94:GOLD,place.x+.5f,place.z+.5f));
                }
                Wildlife.Animal bow=w.wildlife.bow;
                if(bow!=null){
                    Point event=new Point("Regenbogen","☀",GOLD,bow.x+.5f,bow.z+.5f);
                    event.rainbow=true;points.add(event);
                }
                if(s!=null&&g.hints())for(OnlineSession.Player player:s.players){
                    if(player.uid.equals(s.firebase.uid))continue;
                    Point p=new Point(player.name,"●",OnlineWorld.color(player.uid),0,0);
                    p.player=player.uid;if(p.locate(w,s))points.add(p);
                }
                for(Pets.Pet pet:w.pets.all.values())if(pet.owner==w.pets.local){
                    Point p=new Point(pet.name,pet.mode==Pets.ZOO?"◆":"♥",0xffffa7cd,pet.px,pet.pz);
                    p.pet=pet.id;points.add(p);
                }
                w.atlas.shared.forEach((cell,p)->add(p,cell));
            }
            for(String value:personal)try{add(Atlas.Pin.decode(value,w.width),-1);}catch(java.io.IOException ignored){}
            chart.invalidate();
        }
        void button(LinearLayout bar,String text,Runnable action){
            TextView b=ui.button(text,GREEN,Color.WHITE,action);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);
            lp.setMargins(dp(2),0,dp(2),0);bar.addView(b,lp);
        }
        void show(){
            LinearLayout root=ui.line(false),bar=ui.line(true);
            root.setBackgroundColor(INK);
            if(android.os.Build.VERSION.SDK_INT>=30){
                root.setOnApplyWindowInsetsListener((v,insets)->{
                    Insets edges=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                    v.setPadding(edges.left,edges.top,edges.right,edges.bottom);
                    return insets;
                });
            }else root.setFitsSystemWindows(true);
            HorizontalScrollView nav=new HorizontalScrollView(a);
            bar.setPadding(dp(4),dp(4),dp(4),dp(4));nav.addView(bar);root.addView(nav);
            button(bar,"Zurück",dialog::dismiss);
            button(bar,"Ziele",this::list);
            if(goal!=null)button(bar,"Ziel aus",()->{goal=null;dialog.dismiss();});
            button(bar,"Ich",()->chart.focus(w.x,w.z));
            button(bar,"＋",()->chart.zoom(1.7f));
            button(bar,"−",()->chart.zoom(1/1.7f));
            button(bar,"Hier markieren",()->edit(null,(int)w.x,(int)w.z));
            root.addView(chart,new LinearLayout.LayoutParams(-1,0,1));
            TextView hint=ui.text("↑ Norden   ·   Tippe auf einen Ort"+(s!=null&&s.readyRegions.size()<s.side*s.side?"   ·   Dunkler = Grundlandschaft":""),13,PAPER);
            hint.setGravity(Gravity.CENTER);hint.setPadding(0,dp(4),0,dp(4));root.addView(hint);
            dialog.setContentView(root);dialog.setOnDismissListener(d->a.resumePlay());
            refresh();dialog.show();
            new Thread(()->{
                int[] pixels=Atlas.pixels(w,s==null?null:s.readyRegions,s==null?w.seed:s.seed,GameView.COLORS);
                Bitmap image=Bitmap.createBitmap(pixels,w.width,w.depth,Bitmap.Config.ARGB_8888);
                a.handler.post(()->{if(dialog.isShowing()){chart.image=image;chart.invalidate();}});
            },"Weltkarte").start();
        }
        String label(Point p){
            String kind=p.rainbow?"Wetter":p.player!=null?"Spieler":p.pet>=0?(p.symbol.equals("◆")?"Zoo":"Haustier"):p.cell>=0?"Alle":p.pin!=null?"Privat":"Ort";
            return p.symbol+" "+p.name+" · "+kind+" · "+p.distance(w);
        }
        void list(){
            refresh();
            String[] names=new String[points.size()];
            for(int i=0;i<names.length;i++)names[i]=label(points.get(i));
            AlertDialog.Builder b=new Kids.Builder(a).setTitle("Ziele · "+ui.profile(ui.slot)).setNegativeButton("Zurück",null);
            if(names.length==0)b.setMessage("Tippe auf die Karte, um deinen ersten Ort zu markieren.");
            else b.setItems(names,(d,i)->{Point p=points.get(i);chart.focus(p.x,p.z);details(p);});
            b.show();
        }
        void details(Point p){
            AlertDialog.Builder b=new Kids.Builder(a).setTitle(label(p)).setMessage("X "+(int)p.x+"   /   Z "+(int)p.z)
                .setPositiveButton("Als Ziel",(d,i)->{goal=p;dialog.dismiss();}).setNegativeButton("Zurück",null);
            if(p.pin==null||p.pin.owner==0||p.pin.owner==w.pets.local){
                b.setNeutralButton(p.pin==null?"Markieren":"Bearbeiten",(d,i)->edit(p.pin==null?null:p,(int)p.x,(int)p.z));
            }
            b.show();
        }
        void edit(Point old,int x,int z){
            Atlas.Pin pin=old==null?null:old.pin;
            LinearLayout box=ui.line(false);
            box.setPadding(dp(16),0,dp(16),0);
            EditText name=new EditText(a);name.setSingleLine(true);name.setHint("Name, z. B. Hafen");
            name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
            if(pin!=null)name.setText(pin.name);
            box.addView(a.kids.dice(name,Kids.PLACES,true));
            int[] choice={pin==null?0:pin.icon,pin==null?0:pin.color};
            for(int row=0;row<2;row++){
                int r=row;
                LinearLayout line=ui.line(true);box.addView(line);
                for(int i=0;i<Atlas.ICONS.length;i++){
                    int j=i;
                    TextView item=ui.button(row==0?Atlas.ICONS[i]:"●",INK,row==0?PAPER:Atlas.COLORS[i],()->{
                        choice[r]=j;
                        for(int k=0;k<line.getChildCount();k++)line.getChildAt(k).setBackground(ui.panel(k==j?GREEN:INK,8));
                    });
                    String description=r==0?new String[]{"Stern","Fahne","Raute","Haus","Anker","Herz"}[j]:
                        new String[]{"Gelb","Rot","Blau","Grün","Lila","Weiß"}[j];
                    item.setContentDescription(description);a.kids.listen(item,description);
                    item.setPadding(0,0,0,0);item.setTextSize(23);
                    if(i==choice[row])item.setBackground(ui.panel(GREEN,8));
                    line.addView(item,new LinearLayout.LayoutParams(0,-2,1));
                }
            }
            CheckBox shared=new CheckBox(a);shared.setText(R.string.map_share);
            a.kids.listen(shared,"Wenn du hier ein Häkchen setzt, sehen alle Spieler diese Markierung.");
            shared.setChecked(pin!=null&&pin.owner!=0);shared.setEnabled(pin==null);
            if(s!=null&&s.modern instanceof OnlineV6)box.addView(shared);
            ScrollView scroll=new ScrollView(a);scroll.addView(box);
            AlertDialog.Builder b=new Kids.Builder(a).setTitle("Markierung · X "+x+" / Z "+z).setView(scroll)
                .setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null);
            if(old!=null)b.setNeutralButton("Löschen",(d,i)->new Kids.Builder(a).setTitle(pin.name+" löschen?")
                .setPositiveButton("Löschen",(dd,j)->save(old,null)).setNegativeButton("Abbrechen",null).show());
            AlertDialog editor=b.show();
            editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{
                    Atlas.Pin next=new Atlas.Pin(shared.isChecked()?w.pets.local:0,x,z,choice[0],choice[1],name.getText().toString());
                    if(save(old,next))editor.dismiss();
                }catch(IllegalArgumentException e){name.setError(e.getMessage());}
            });
        }
        boolean save(Point old,Atlas.Pin next){
            if(w!=g.world)return false;
            if(old!=null?old.cell>=0:next.owner!=0){
                if(s==null||s.world!=w||!s.healthy||s.streaming||!(s.modern instanceof OnlineV6)){
                    a.toast("Bitte warten, bis die Welt verbunden ist");return false;
                }
                try{((OnlineV6)s.modern).pin(old==null?-1:old.cell,old==null?null:old.pin,next);}
                catch(IllegalArgumentException busy){a.toast(busy.getMessage());return false;}
                dialog.dismiss();
            }else{
                if(old!=null)personal.remove(old.pin.encode());
                if(next!=null)personal.add(next.encode());
                prefs.edit().putStringSet(key,new HashSet<>(personal)).apply();
                refresh();
            }
            if(old!=null&&goal!=null&&goal.pin!=null&&goal.pin.encode().equals(old.pin.encode()))goal=null;
            return true;
        }
        final class Chart extends View {
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            final RectF target=new RectF();
            final ScaleGestureDetector pinch;
            final GestureDetector gestures;
            Bitmap image;
            float cx=w.width/2f,cz=w.depth/2f,level=1;
            Chart(){
                super(a);
                setContentDescription("Weltkarte · Tippen zum Markieren, zwei Finger zum Zoomen");
                pinch=new ScaleGestureDetector(a,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
                    @Override public boolean onScale(ScaleGestureDetector d){
                        float dx=d.getFocusX()-getWidth()/2f,dz=d.getFocusY()-getHeight()/2f,before=scale();
                        zoom(d.getScaleFactor());cx+=dx*(1/before-1/scale());cz+=dz*(1/before-1/scale());limit();return true;
                    }
                });
                gestures=new GestureDetector(a,new GestureDetector.SimpleOnGestureListener(){
                    @Override public boolean onDown(MotionEvent e){return true;}
                    @Override public boolean onScroll(MotionEvent e,MotionEvent f,float dx,float dy){
                        if(!pinch.isInProgress()){cx+=dx/scale();cz+=dy/scale();limit();}return true;
                    }
                    @Override public boolean onSingleTapUp(MotionEvent e){
                        float x=cx+(e.getX()-getWidth()/2f)/scale(),z=cz+(e.getY()-getHeight()/2f)/scale();
                        Point best=null;double near=dp(16);
                        for(Point p:points){
                            double distance=Math.hypot(p.x-x,p.z-z)*scale();
                            if(distance<=near){near=distance;best=p;}
                        }
                        if(best!=null)details(best);
                        else if(x>=0&&z>=0&&x<w.width&&z<w.depth)details(new Point("Hier","⚑",GOLD,(int)x+.5f,(int)z+.5f));
                        return true;
                    }
                });
            }
            float scale(){return level*Math.max(1,Math.min(getWidth(),getHeight())-dp(24))/w.width;}
            void limit(){
                cx=Math.max(0,Math.min(w.width,cx));cz=Math.max(0,Math.min(w.depth,cz));
                if(level==1){cx=w.width/2f;cz=w.depth/2f;}invalidate();
            }
            void zoom(float factor){level=Math.min(24,Math.max(1,level*factor));limit();}
            void focus(float x,float z){cx=x;cz=z;level=Math.max(3,level);limit();}
            @Override public boolean performClick(){super.performClick();return true;}
            @Override public boolean onTouchEvent(MotionEvent event){
                pinch.onTouchEvent(event);gestures.onTouchEvent(event);
                if(event.getActionMasked()==MotionEvent.ACTION_UP)performClick();
                return true;
            }
            void dot(Canvas c,float x,float z,int color,String icon){
                float xx=target.left+x*scale(),yy=target.top+z*scale();
                paint.setColor(INK);c.drawCircle(xx,yy,dp(11),paint);
                paint.setColor(color);c.drawText(icon,xx,yy+dp(5),paint);
            }
            @Override protected void onDraw(Canvas c){
                super.onDraw(c);c.drawColor(0xff102f35);
                float left=getWidth()/2f-cx*scale(),top=getHeight()/2f-cz*scale();
                target.set(left,top,left+w.width*scale(),top+w.depth*scale());
                paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(dp(16));paint.setColor(PAPER);
                if(image==null){c.drawText("Karte wird gezeichnet …",getWidth()/2f,getHeight()/2f,paint);return;}
                paint.setFilterBitmap(false);c.drawBitmap(image,null,target,paint);
                for(Point p:points)dot(c,p.x,p.z,p.color,p.symbol);
                dot(c,w.x,w.z,GOLD,Atlas.arrow(-Math.sin(w.yaw),-Math.cos(w.yaw),0));
            }
        }
    }
}
