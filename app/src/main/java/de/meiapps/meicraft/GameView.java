package de.meiapps.meicraft;

import android.content.*;
import android.graphics.*;
import android.opengl.GLSurfaceView;
import android.view.*;
import android.widget.FrameLayout;

final class GameView {
    final FrameLayout root;
    final DiscoveryBook book;final WorldMap map;
    final ShipControls helm=new ShipControls(this);
    final MainActivity activity; final TrackControls rail;final MachineControls drives;final ArtTools art;final MechanicsController mechanics;final GLSurfaceView gl;final VoxelRenderer renderer;final Hud hud;
    volatile World world,renderedWorld;
    volatile boolean economy;
    volatile boolean lookOnly,showPlayerHints=true;
    volatile int[] target;
    volatile float forward,strafe,vertical;
    volatile float turnX,turnY,miningProgress;volatile boolean mineHeld;
    final Object inputLock=new Object();
    float velocityY,pushX,pushY,pushZ;boolean grounded;
    void resetMotion(){velocityY=pushX=pushY=pushZ=0;grounded=false;}
    int moveId=-1,lookId=-1,verticalId=-1,mineId=-1;float lookX,lookY,knobX,knobY,mineTime;int[] miningTarget;volatile String status="";volatile long statusUntil;
    static final int[] COLORS={0,0xff79b94f,0xff986a45,0xff8c9397,0xffdfcd91,0xff9c7246,0xff47944d,0xffbd6954,0xffb9e1e8,0xffbf955f,0xff3c9dbd,0xffffdb76,0xffe8f4f7,0xffaa8b77,0xffbac4ca,0xffff6624,0xff634a42,0xff6c7077,0xff242832,0xff474c57,0xff69d8e8,0xfff4a54a,0xffb9b4f5,0xff626d83};
    GameView(MainActivity activity,World world){this.activity=activity;book=new DiscoveryBook(this);map=new WorldMap(this);art=new ArtTools(this);drives=new MachineControls(this);rail=new TrackControls(this);mechanics=new MechanicsController(activity);root=new FrameLayout(activity);this.world=world;economy=activity.getSharedPreferences("play-settings",0).getBoolean("economy",false);lookOnly=activity.getSharedPreferences("play-settings",0).getBoolean("lookOnly",false);showPlayerHints=activity.getSharedPreferences("play-settings",0).getBoolean("showPlayerHints",true);
        gl=new GLSurfaceView(activity);gl.setEGLContextClientVersion(2);gl.setPreserveEGLContextOnPause(true);renderer=new VoxelRenderer(this);gl.setRenderer(renderer);root.addView(gl,new FrameLayout.LayoutParams(-1,-1));hud=new Hud(activity);root.addView(hud,new FrameLayout.LayoutParams(-1,-1));root.setKeepScreenOn(true);
    }
    Context getContext(){return activity;}
    void setLookOnly(boolean enabled){lookOnly=enabled;clearInput();activity.getSharedPreferences("play-settings",0).edit().putBoolean("lookOnly",enabled).apply();message(enabled?"Umschauen · Mechaniken bleiben aktiv":"Bauen und Abbauen wieder aktiv");}
    void playMode(){activity.paused=true;clearInput();new Kids.Builder(activity).setTitle("Spielmodus").setSingleChoiceItems(new String[]{"Bauen · Blöcke setzen und abbauen","Umschauen · nur bewegen, Mechaniken aktiv"},lookOnly?1:0,(d,n)->{setLookOnly(n==1);d.dismiss();}).setNegativeButton("Zurück",null).setOnDismissListener(d->activity.resumePlay()).show();}
    boolean hints(){return showPlayerHints&&!world.play.seeking;}
    void setPlayerHints(boolean enabled){showPlayerHints=enabled;renderer.playerLabels=java.util.Collections.emptyList();activity.getSharedPreferences("play-settings",0).edit().putBoolean("showPlayerHints",enabled).apply();message(enabled?"Karte und Spielernamen sichtbar":"Versteckspiel · Karte und Spielernamen ausgeblendet");}
    void visibilitySettings(){activity.paused=true;clearInput();new Kids.Builder(activity).setTitle("Anzeigehilfen").setSingleChoiceItems(new String[]{"Anzeigen · Weltkarte und Spielernamen","Ausblenden · Versteckspielen"},showPlayerHints?0:1,(d,n)->{setPlayerHints(n==0);d.dismiss();}).setNegativeButton("Zurück",null).setOnDismissListener(d->activity.resumePlay()).show();}
    void replace(World next){map.goal=null;helm.reset();renderer.afterFirstFrame=null;rail.preview=null;rail.saving=null;rail.tool=-1;drives.cancel();art.spraying=false;mechanics.cancel();hud.bar.selected=-1;clearInput();world=next;resetMotion();target=null;}
    void clearInput(){synchronized(inputLock){forward=strafe=vertical=turnX=turnY=miningProgress=0;mineHeld=false;hud.barId=-1;moveId=lookId=verticalId=mineId=-1;knobX=knobY=0;}endMining();}
    void endMining(){mineHeld=false;miningProgress=0;gl.queueEvent(()->{mineTime=0;miningTarget=null;});}
    void message(String text){status=text==null||text.isEmpty()?"Aktion konnte nicht ausgeführt werden":text;statusUntil=System.currentTimeMillis()+1800;activity.kids.hint(status);}
    void edit(boolean place){gl.queueEvent(()->{World w=world;synchronized(w){if(w.boat.active||w.tracks.ride.active()||helm.edit(w))return;int[] hit=w.ray(6);if(drives.capture(w,hit,place)||mechanics.capture(w,hit))return;if(lookOnly){message("Umschauen · Bauen und Abbauen gesperrt");return;}if(rail.pending()){rail.edit(w,hit,place);return;}if(hit==null){message("Näher an einen Block herangehen");return;}if(rail.tool>=0){rail.edit(w,hit,place);return;}if(art.spraying&&w.tracks.get(w,hit[0],hit[1],hit[2])!=null){message("Erst die Schiene entfernen");return;}if(art.spraying&&w.machines.occupied(w,hit[0],hit[1],hit[2])){message("Dieser Block gehört zu einem Antrieb");return;}if(art.spraying){art.paint(w,hit,place);return;}if(!place&&Nature.liquid(w.get(hit[0],hit[1],hit[2]))){if(w.online){OnlineSession session=activity.online==null?null:activity.online.session;if(session!=null)session.edit(hit[0],hit[1],hit[2],0);return;}message(w.scoopLiquid(hit[0],hit[1],hit[2]));renderer.dirty(hit[0],hit[2]);return;}int x=hit[place?3:0],y=hit[place?4:1],z=hit[place?5:2];if(w.machines.occupied(w,x,y,z)){message("Für einen Antrieb reserviert");return;}if(place&&w.selected==10&&art.water(w,x,y,z))return;if(place&&w.overlapsPlayer(x,y,z)){message("Hier stehst du selbst");return;}if(place&&w.story&&w.progress.inventory[w.selected]==0){message("Erst "+World.NAMES[w.selected]+" sammeln oder herstellen");return;}if(w.online){OnlineSession session=activity.online==null?null:activity.online.session;if(session!=null)session.edit(x,y,z,place?w.selected:0);return;}int minedBlock=place?0:w.get(x,y,z);if(place?w.place(x,y,z,w.selected):w.mine(x,y,z)){renderer.dirty(x,z);if(!place)renderer.miningDebris(x,y,z,minedBlock);}else message(place?"Hier kannst du keinen Block setzen":w.miningProblem(x,y,z));}});}
    void mining(float dt){World w=world;if(lookOnly||!w.story||!mineHeld){mineTime=0;miningTarget=null;miningProgress=0;return;}if(!w.online&&w.survival.attack(w)){mineTime=0;miningTarget=null;miningProgress=0;return;}int[] hit=w.ray(6);if(hit!=null&&Nature.liquid(w.get(hit[0],hit[1],hit[2]))){if(mineTime==0){if(w.online){OnlineSession session=activity.online==null?null:activity.online.session;if(session!=null)session.edit(hit[0],hit[1],hit[2],0);}else{message(w.scoopLiquid(hit[0],hit[1],hit[2]));renderer.dirty(hit[0],hit[2]);}}mineTime+=dt;miningProgress=0;return;}if(hit==null){mineTime=0;miningTarget=null;miningProgress=0;return;}String problem=w.miningProblem(hit[0],hit[1],hit[2]);if(!problem.isEmpty()){mineTime=0;miningProgress=0;miningTarget=null;if(statusUntil<System.currentTimeMillis())message(problem);return;}
        if(miningTarget==null||hit[0]!=miningTarget[0]||hit[1]!=miningTarget[1]||hit[2]!=miningTarget[2]){mineTime=0;miningTarget=hit;}
        mineTime+=dt;float duration=w.progress.seconds(w.get(hit[0],hit[1],hit[2]));miningProgress=Math.min(1,mineTime/duration);
        if(mineTime>=duration){if(w.online){OnlineSession session=activity.online==null?null:activity.online.session;if(session!=null)session.edit(hit[0],hit[1],hit[2],0);}else{int minedBlock=w.get(hit[0],hit[1],hit[2]);if(w.mine(hit[0],hit[1],hit[2])){renderer.dirty(hit[0],hit[2]);renderer.miningDebris(hit[0],hit[1],hit[2],minedBlock);}else message("Dein Vorrat ist voll");}mineTime=0;miningProgress=0;miningTarget=null;}
    }
    boolean petAnimal(){
        World w=world;
        synchronized(w){
            if(helm.driving>=0||drives.editing()||mechanics.stage!=0)return false;
            Wildlife.Animal animal=w.wildlife.target(w);
            if(animal==null)return false;
            book.collect(Discovery.bit(Habitats.entry(animal.kind)));
            new PetControls(this).interact(animal);return true;
        }
    }
    boolean boatAction(){
        World w=world;
        synchronized(w){
            if(w.boat.active){
                w.boat.leave();resetMotion();clearInput();message("Ausgestiegen");return true;
            }
            if(w.tracks.ride.active()||drives.editing()||mechanics.stage!=0)return false;
            int[] hit=w.ray(5);
            if(hit==null||w.get(hit[0],hit[1],hit[2])!=10)return false;
            try{
                w.boat.launch(w,hit[0],hit[1],hit[2]);
                rail.tool=-1;art.spraying=false;resetMotion();clearInput();
            }catch(IllegalArgumentException ex){message(ex.getMessage());}
            return true;
        }
    }
    boolean sail(World w,OnlineSession s,float dt,float fw,float st){
        if(!w.boat.active)return false;
        if(w.online&&(s.streaming||!s.healthy)){
            w.boat.speed=0;w.boat.notice="Warte auf Verbindung";w.yaw=w.boat.heading;return true;
        }
        w.boat.tick(w,dt,fw,st);
        if(!w.boat.active){message(w.boat.notice);resetMotion();clearInput();}
        return true;
    }
    void tick(float dt){World w=world;OnlineSession online=activity.online==null?null:activity.online.session;if(w.online&&(online==null||online.loading))return;float tx,ty;synchronized(inputLock){tx=turnX;ty=turnY;turnX=turnY=0;}
        if(helm.exterior!=null){
            helm.orbitYaw+=tx*.008f;
            helm.orbitPitch=Math.max(-.8f,Math.min(.8f,helm.orbitPitch+ty*.006f));
        }else if(w.tracks.ride.active()){
            if(tx!=0||ty!=0)w.tracks.ride.look(w,-tx*.004f,-ty*.004f);
        }else{
            if(helm.driving<0)w.yaw-=tx*.004f;if(w.online)w.yaw=(float)Math.IEEEremainder(w.yaw,Math.PI*2);w.pitch=Math.max(-1.48f,Math.min(1.48f,w.pitch-ty*.004f));
        }
        float fw=forward,st=strafe,len=(float)Math.sqrt(fw*fw+st*st);if(len>1){fw/=len;st/=len;}
        if(w.play.hide>0){fw=st=vertical=0;}
        float speed=w.flying?7:4.3f;float dx=(- (float)Math.sin(w.yaw)*fw+(float)Math.cos(w.yaw)*st)*speed;float dz=(- (float)Math.cos(w.yaw)*fw-(float)Math.sin(w.yaw)*st)*speed;

        if(w.online&&online!=null&&(!online.canMove(w.x+dx*dt,w.z)||!online.canMove(w.x,w.z+dz*dt))&&statusUntil<System.currentTimeMillis())message("Umgebung wird nachgeladen …");
        int steps=Math.max(1,(int)Math.ceil(dt/.012f));float step=dt/steps;
        drives.step(w,dt);
        boolean portals=art.ready(w,online);
        boolean riding=helm.tick(w,online,dt,fw,st,-tx*.004f)||sail(w,online,dt,fw,st)||rail.tick(w,online,dt);
        if(w.play.ride!=null){
            if(riding||vertical!=0||w.online&&!online.canMove(w.x,w.z))w.play.leave();
            else{
                float ox=w.x,oy=w.y,oz=w.z;
                riding=w.play.move(w,dt);
                if(w.online&&!online.canMove(w.x,w.z)){w.x=ox;w.y=oy;w.z=oz;w.play.leave();message("Umgebung lädt noch");}
                resetMotion();
            }
        }
        if(w.home.sit(w,riding||len>.12f||vertical!=0)){riding=true;resetMotion();}
        for(int i=0;!riding&&i<steps;i++){
            float vx=dx+pushX,vz=dz+pushZ;
            if((!w.online||online.canMove(w.x+vx*step,w.z))&&!w.collides(w.x+vx*step,w.y,w.z))w.x+=vx*step;
            else vx=pushX=0;
            if((!w.online||online.canMove(w.x,w.z+vz*step))&&!w.collides(w.x,w.y,w.z+vz*step))w.z+=vz*step;
            else vz=pushZ=0;
            boolean swimming=w.get((int)Math.floor(w.x),(int)Math.floor(w.y-1.55f),(int)Math.floor(w.z))==10;
            if(w.flying){velocityY=vertical*5.5f+pushY;}else if(swimming){velocityY=vertical>0?7:Math.max(-1.8f,velocityY-3*step);}else{if(vertical>0&&grounded){velocityY=7;grounded=false;}velocityY=Math.max(-20,velocityY-(w.moon?Moon.GRAVITY:20)*step);}
            float yy=w.y+velocityY*step;if(!w.collides(w.x,yy,w.z)){w.y=yy;grounded=false;}else{grounded=velocityY<0;velocityY=pushY=0;}
            if(portals&&art.cross(w,vx,velocityY,vz))break;
            // Keep the launch in midair, brake quickly when landing or swimming.
            float drag=Math.max(0,1-step*(grounded||swimming?9f:w.flying?3f:.65f));
            pushX*=drag;pushZ*=drag;pushY*=drag;
            if(Math.abs(pushX)<.01f)pushX=0;
            if(Math.abs(pushY)<.01f)pushY=0;
            if(Math.abs(pushZ)<.01f)pushZ=0;
        }
        if(!riding&&!w.flying&&grounded&&w.play.bounce(w)){velocityY=13;grounded=false;}
        w.play.tick(w,dt);
        if(!w.play.notice.isEmpty()){message(w.play.notice);w.play.notice="";}
        if(!w.online)w.nature.tick(w,dt);
        long time=art.now();
        if(w.online&&online!=null&&!w.pets.all.isEmpty()){
            for(OnlineSession.Player remote:online.players){
                if(remote.uid.equals(online.firebase.uid)||time-remote.serverTime>4500)continue;
                long who=Pets.owner(remote.uid);
                for(Pets.Pet pet:w.pets.all.values())if(pet.owner==who&&pet.mode==Pets.FOLLOW)
                    pet.leader(remote.x+remote.sector%online.side*World.W,remote.y,
                        remote.z+remote.sector/online.side*World.D,time);
            }
        }
        boolean beforeRainbow=w.weather.rainbow;
        if(!w.moon)w.weather.tick(w.seed,time);
        if(w.online){
            OnlineRealtime live=online.realtime;
            w.horizon.setting=live==null?0:live.season;
        }else if(w.horizon.setting<0){
            int legacy=map.prefs.getInt("season:"+map.worldKey(w,null),0);
            w.horizon.setting=legacy>=0&&legacy<Horizon.MONTHS.length?legacy:0;
        }
        w.horizon.season=w.moon?0:Horizon.seasonAt(w.horizon.setting,time);
        if(w.home.wakeUntil>time&&w.home.wakeUntil-time<=720000){
            if(w.online)w.weather.solarTime=0;
            else if(!w.story)w.weather.dusk=0;
        }
        if(w.village!=null)w.village.tick(w,time);
        if(!w.moon)w.wildlife.tick(w,time);
        if(!beforeRainbow&&w.weather.rainbow&&w.wildlife.bow!=null)
            message("Regenbogen! Schau auf die Weltkarte unter Ziele.");
        if(w.adventure!=null){
            int last=w.adventure.active;
            w.adventure.tick(w,time,dt,book.slot,book.treasures);
            if(last!=w.adventure.active&&w.adventure.active>=0)
                message("Schatzplatte! Öffne im Menü die Schatzkarte.");
        }
        if(!activity.paused)book.observe(w,dt,target);
        if(online!=null&&w.online)online.position(w);
        if(w.survival.tick(w,dt)){w.play.leave();w.play.stopRace();w.boat.leave();if(w.tracks.ride.active())w.tracks.ride.stop("");resetMotion();clearInput();}
        mining(dt);mechanics.tick(w,dt);
        if(!w.forge.notice.isEmpty()){message(w.forge.notice);w.forge.notice="";}
        if(!w.survival.notice.isEmpty()){message(w.survival.notice);w.survival.notice="";}
    }
    final class Hud extends View {
        PlayActions shown=PlayActions.NONE;
        float actionLeft;
        final Typeface medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
        final Paint p=new Paint(3);final RectF rect=new RectF();float scale=1,offsetX,offsetY;float joyX=111,joyY=390,designW=960,designH=540,mineX=826,placeX=897,actionY=300,upX=897,downX=826,flyY=390,barX=260,barY=472,paletteX=716;
        final MaterialBar bar=new MaterialBar();int barId=-1;final Bitmap atlas;final Rect tile=new Rect();final RectF icon=new RectF();
        Hud(Context context){super(context);Bitmap image=null;try(java.io.InputStream in=context.getAssets().open("blocks.png")){image=BitmapFactory.decodeStream(in);}catch(java.io.IOException ignored){}atlas=image;}
        void box(Canvas c,float x,float y,float w,float h,int color){p.setColor(color);rect.set(x,y,x+w,y+h);c.drawRoundRect(rect,13,13,p);}
        void text(Canvas c,String s,float x,float y,float size,int color){p.setColor(color);p.setTextSize(size);p.setTypeface(medium);c.drawText(s,x,y,p);}
        void center(Canvas c,String s,float x,float y,float size,int color){p.setTextSize(size);text(c,s,x-p.measureText(s)/2,y,size,color);}
        void layoutHud(){
            int left=0,right=0,top=0,bottom=0;
            if(android.os.Build.VERSION.SDK_INT>=28){WindowInsets insets=getRootWindowInsets();if(insets!=null&&insets.getDisplayCutout()!=null){DisplayCutout cutout=insets.getDisplayCutout();left=cutout.getSafeInsetLeft();right=cutout.getSafeInsetRight();top=cutout.getSafeInsetTop();bottom=cutout.getSafeInsetBottom();}}
            boolean portrait=getHeight()-top-bottom>getWidth()-left-right;
            designW=portrait?540:960;designH=portrait?960:540;
            joyY=portrait?810:390;
            mineX=portrait?379:826;placeX=portrait?489:897;actionY=portrait?660:300;upX=portrait?489:897;downX=portrait?379:826;flyY=portrait?790:390;barX=portrait?26:260;barY=portrait?900:472;paletteX=portrait?474:716;
            scale=Math.min((getWidth()-left-right)/designW,(getHeight()-top-bottom)/designH);offsetX=left+(getWidth()-left-right-designW*scale)/2;offsetY=top+(getHeight()-top-bottom-designH*scale)/2;
        }
        @Override protected void onDraw(Canvas c){World drawing=world;if(drawing==null)return;synchronized(drawing){super.onDraw(c);long flash=art.flash-System.currentTimeMillis();if(flash>0)c.drawColor(((int)Math.min(160,flash/2)<<24)|0x99edff);layoutHud();c.save();c.translate(offsetX,offsetY);c.scale(scale,scale);
            if(helm.onFlight){
                long left=helm.remaining;
                Ships.Hull rocket=helm.exterior;
                float mid=designW/2f;
                if(rocket!=null){
                    shown=PlayActions.NONE;
                    boolean travel=Float.isFinite(rocket.bow);
                    String phase=travel?(drawing.moon?"Zur Erde":"Zum Mond"):
                        left>Rocket.LEG+Rocket.COAST?"Ins All":left>Rocket.LEG?"Im All":"Rückflug";
                    box(c,mid-96,18,192,42,0xcc153d42);
                    center(c,phase,mid,46,22,0xffffdb76);
                    center(c,"‹   Wischen für Rundumblick   ›",mid,designH-24,16,Color.WHITE);
                    box(c,designW-93,18,72,49,0xcc153d42);
                    center(c,"☰",designW-57,51,25,Color.WHITE);
                    c.restore();return;
                }
                if(left>Rocket.IGNITION||left<=Rocket.APPROACH||left>Rocket.SPACE){
                    String cue=left>Rocket.IGNITION?Long.toString((left-Rocket.IGNITION+999)/1000):
                            left>Rocket.SPACE?"Los!":"Landung";
                    float y=designH*.37f;
                    box(c,mid-102,y-41,204,82,0xdd153d42);
                    center(c,cue,mid,y+17,48,0xffffdb76);
                }
            }
            box(c,20,16,221,55,0xbb153d42);text(c,"meiCraft",34,41,23,0xffffdb76);text(c,world.moon?"MOND · "+(world.online?"ONLINE":"OFFLINE"):world.online?"ONLINE · "+Story.TOOLS[world.progress.tool()]:world.story?"STORY · "+Story.TOOLS[world.progress.tool()]:"OFFLINE · KREATIV",35,59,11,0xffd1e8e6);
            box(c,designW-93,18,72,49,0xcc153d42);center(c,"☰",designW-57,51,25,Color.WHITE);
            World w=world;int[] hit=target;
            if(showPlayerHints)for(VoxelRenderer.PlayerLabel label:renderer.petLabels){
                float xx=(label.x-offsetX)/scale,yy=(label.y-offsetY)/scale;
                p.setTextSize(13);p.setTypeface(medium);float half=p.measureText(label.name)/2+9;
                box(c,xx-half,yy-15,half*2,21,0xdd153d42);center(c,label.name,xx,yy,13,label.color);
            }
            box(c,designW-200,18,96,49,0xdd153d42);
            center(c,"Bauen",designW-152,49,16,Color.WHITE);
            shown=PlayActions.choose(GameView.this,w,hit);
            actionLeft=designW-(w.boat.active||drives.cabin(w)!=null?365:177);
            if(shown!=PlayActions.NONE){
                box(c,actionLeft,actionY-94,151,52,0xffffdb76);
                center(c,"⚙ "+shown.label,actionLeft+75,actionY-62,16,0xff153d42);
            }
            OnlineSession online=activity.online==null?null:activity.online.session;if(w.online&&online!=null){box(c,20,80,340,32,0xbb153d42);text(c,online.loading||online.streaming?"Umgebung wird nachgeladen …":online.healthy?(online.side*World.W)+" × "+(online.side*World.D)+" · X "+(int)w.x+" / Z "+(int)w.z+" · "+w.weather.phase():"Verbindung unterbrochen · Bauen pausiert",30,101,12,Color.WHITE);drawWorldMap(c,online);if(hints())for(VoxelRenderer.PlayerLabel label:renderer.playerLabels){float xx=(label.x-offsetX)/scale,yy=(label.y-offsetY)/scale;center(c,label.name,xx,yy,12,label.color);}}
            {box(c,250,18,80,49,w.story&&w.progress.ready()?0xfff6d16c:0xcc153d42);center(c,w.online?"WERKBANK":w.story?"STORY":"MODUS",290,49,w.online?11:14,w.story&&w.progress.ready()?0xff153d42:Color.WHITE);if(w.story&&!w.online){float yy=w.online||designW<960?122:80;box(c,20,yy,designW<960?500:410,48,0xbb153d42);text(c,w.progress.goal(),31,yy+20,12,Color.WHITE);text(c,"− halten: abbauen · STORY: Auftrag / Rezepte",31,yy+38,11,0xffd1e8e6);}}
            String route=map.route(w,online);
            if(route!=null){float top=w.online?116:w.story?(designW<960?174:132):80;
                box(c,20,top,268,31,0xdd153d42);text(c,route,30,top+21,14,0xffffdb76);}
            if(hit!=null){box(c,(designW-266)/2,designW<960?132:20,266,31,0x99152c32);center(c,(w.nature.spring(hit[0],hit[1],hit[2])?"Lavaquelle · nachfüllbar":w.nature.stream(hit[0],hit[1],hit[2])?Moon.label(w,w.get(hit[0],hit[1],hit[2]))+" · fließend":Moon.label(w,w.get(hit[0],hit[1],hit[2]))+(w.forge.heat(hit[0],hit[1],hit[2])>0?" · glüht "+Math.round(w.forge.heat(hit[0],hit[1],hit[2])*100)+" %":"")),designW/2,designW<960?153:41,15,Color.WHITE);}
            float cx=(getWidth()/2f-offsetX)/scale,cy=(getHeight()/2f-offsetY)/scale;p.setColor(0xddffffff);p.setStrokeWidth(2);c.drawLine(cx-10,cy,cx-3,cy,p);c.drawLine(cx+3,cy,cx+10,cy,p);c.drawLine(cx,cy-10,cx,cy-3,p);c.drawLine(cx,cy+3,cx,cy+10,p);
            if(helm.onFlight||w.moon){
                box(c,6,6,designW-12,7,0xcc79ddf4);
                box(c,6,designH-13,designW-12,7,0xcc79ddf4);
                box(c,6,6,7,designH-12,0xaa427992);
                box(c,designW-13,6,7,designH-12,0xaa427992);
                box(c,designW/2-85,86,170,28,0xee162e40);
                center(c,w.moon?"MOND  ·  ⅙ G":"VISIER  ·  AKTIV",designW/2,105,14,0xffacffec);
            }
            if(!helm.line.isEmpty()){
                box(c,designW/2-170,designH-132,340,36,0xe6153d42);
                center(c,helm.line,designW/2,designH-108,15,0xffffdb76);
            }
            if(w.boat.active){
                joystick(c,joyX,joyY,knobX,knobY,"STEUERN");
                int capacity=w.boat.capacity(w);
                button(c,mineX,actionY,"−","LANGSAMER");
                button(c,placeX,actionY,"+","SCHNELLER");
                float engineX=(mineX+placeX)/2;
                box(c,engineX-80,actionY-86,160,40,0xdd153d42);
                center(c,capacity==0?"Lava sammeln":"Lava "+w.boat.power+" / "+capacity,engineX,actionY-68,14,0xffffdb76);
                for(int level=1;level<=4;level++){
                    int color=level<=w.boat.power?0xffff8126:level<=capacity?0xffcbc7a8:0xff415762;
                    box(c,engineX-68+(level-1)*35,actionY-61,31,8,color);
                }
                box(c,designW/2-180,designH-76,360,48,0xe6153d42);
                String state=w.boat.notice.isEmpty()?Math.round(Math.abs(w.boat.speed)*3.6f)+" km/h":w.boat.notice;
                center(c,state,designW/2,designH-46,17,0xffffdb76);
                c.restore();return;
            }
            if(w.tracks.ride.active()){
                box(c,designW/2-145,designH-76,290,48,0xe6153d42);
                box(c,designW/2-75,designH-137,150,49,0xffffdb76);
                center(c,"Geradeaus",designW/2,designH-106,17,0xff153d42);
                if(w.tracks.ride.train>=0)center(c,w.tracks.ride.car==0?"Lok":"Wagen "+w.tracks.ride.car,designW/2,designH-154,16,0xffffdb76);
                center(c,Math.round(w.tracks.ride.speed*3.6f)+" km/h",designW/2,designH-46,18,0xffffdb76);
                c.restore();return;
            }
            joystick(c,joyX,joyY,knobX,knobY,"BEWEGEN");
            if(!lookOnly||drives.editing()||mechanics.stage>0){button(c,mineX,actionY,"−",rail.pending()?"ZURÜCK":rail.tool>=0?"ENTFERNEN":drives.editing()?"ZURÜCK":art.spraying?"LÖSCHEN":w.story&&w.survival.aimed(w)!=null?"ANGRIFF":hit!=null&&Nature.liquid(w.get(hit[0],hit[1],hit[2]))?"EIMER":"ABBAUEN");button(c,placeX,actionY,"+",rail.pending()?(rail.allowed?"BAUEN":"PRÜFEN"):rail.tool>=Tracks.LOOP8?"VORSCHAU":rail.tool>=0?"VERLEGEN":drives.editing()?"WÄHLEN":art.spraying?"SPRÜHEN":"SETZEN");}else{box(c,mineX-35,actionY-25,placeX-mineX+70,50,0xbb153d42);center(c,"UMSCHAUEN",(mineX+placeX)/2,actionY+5,13,0xffffdb76);}
            button(c,upX,flyY,"↑",w.flying||helm.flying(w)?"HOCH":"SPRUNG");if(w.flying||helm.flying(w))button(c,downX,flyY,"↓","RUNTER");
            Machines.Rig lift=drives.cabin(w);
            if(lift!=null){
                liftButton(c,lift,mineX,-1);
                liftButton(c,lift,placeX,1);
            }
            if(w.story&&miningProgress>0){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);p.setColor(0xffffd26b);rect.set(cx-18,cy-18,cx+18,cy+18);c.drawArc(rect,-90,360*miningProgress,false,p);p.setStyle(Paint.Style.FILL);}
            if(bar.selected!=w.selected)bar.reveal(w.selected);c.save();c.clipRect(barX,barY,barX+448,barY+54);for(int b=1;b<World.NAMES.length;b++){float xx=barX+(b-1)*56-bar.offset;if(xx+49<barX||xx>barX+448)continue;box(c,xx,barY,49,52,b==w.selected?0xfff6d16c:0xbb193c43);if(atlas!=null){int t=(b>=17?Materials.tile(b):b==16?21:b==13?16:b==14?17:b==15?18:b==1?13:b);tile.set(t*32,0,t*32+32,32);icon.set(xx+8,barY+6,xx+41,barY+35);p.setFilterBitmap(false);c.drawBitmap(atlas,tile,icon,p);}else box(c,xx+9,barY+8,31,27,COLORS[b]);center(c,""+(w.story?w.progress.inventory[b]:b),xx+24.5f,barY+45,10,b==w.selected?0xff193c43:Color.WHITE);}
            c.restore();if(bar.offset>0)center(c,"‹",barX+4,barY+33,22,Color.WHITE);if(bar.offset<bar.max())center(c,"›",barX+444,barY+33,22,Color.WHITE);
            box(c,paletteX,barY,49,52,0xbb193c43);center(c,"…",paletteX+24,barY+32,25,Color.WHITE);
            int tool=rail.tool;
            center(c,tool>=0?rail.hint(tool):art.spraying?"Sprühdose · "+art.name:Moon.label(w,w.selected)+(w.story?" ("+w.progress.inventory[w.selected]+")":"")+"  ·  "+(w.flying?"Fliegen":"Laufen"),designW/2,barY-14,14,Color.WHITE);
            if(w.story&&!w.online){
                box(c,designW-310,80,290,48,0xcc153d42);
                center(c,w.survival.phase()+" · "+w.survival.secondsToChange()+" s · Gegner "+(w.survival.enemiesEnabled?w.survival.mobs.size():"aus"),designW-165,99,12,Color.WHITE);
                center(c,"Leben "+w.survival.health+"/10 · "+(w.progress.sword?"Eisenschwert":"Hand"),designW-165,118,12,w.survival.health<=4?0xffff8b75:0xffffdb76);
            }
            if(drives.editing()){box(c,(designW-510)/2,barY-100,510,30,0xdd153d42);center(c,drives.hint(),designW/2,barY-80,13,0xffffdb76);}
            else if(mechanics.stage>0){box(c,(designW-440)/2,barY-100,440,30,0xdd153d42);center(c,mechanics.hint()+" · "+mechanics.blocks.size()+"/7",designW/2,barY-80,13,0xffffdb76);}
            if(helm.line.isEmpty()&&!renderer.resourceHint.isEmpty()){box(c,(designW-390)/2,barY-65,390,28,0xbb153d42);center(c,renderer.resourceHint,designW/2,barY-46,12,0xffffdc96);}
            if(statusUntil>System.currentTimeMillis()){box(c,(designW-420)/2,w.story?(w.online||designW<960?186:139):130,420,35,0xcc153d42);center(c,status,designW/2,(w.story?(w.online||designW<960?186:139):130)+23,14,Color.WHITE);}
            Playground play=w.play;
            if(play.start!=null){
                float left=designW/2-106;
                box(c,left,76,212,37,0xe0123038);
                for(int j=0;j<3;j++){
                    p.setColor((play.countdown>1?0:play.countdown>0?1:2)==j?
                        (j==0?0xffff4545:j==1?0xffffce33:0xff68ef82):0xff415058);
                    c.drawCircle(left+16+j*23,94,9,p);
                }
                center(c,play.countdown>0?Integer.toString((int)Math.ceil(play.countdown)):
                    ((int)(-play.countdown*10)/10f)+" s   ★ "+play.passed.size()+"/"+play.total,left+139,101,17,Color.WHITE);
            }
            if(play.hide>0){
                c.drawColor(0xff102f35);
                center(c,"Alle verstecken!",designW/2,175,29,0xffffdb76);
                center(c,Integer.toString((int)Math.ceil(play.hide)),designW/2,260,65,Color.WHITE);
                center(c,"Zum Abbrechen tippen",designW/2,318,16,Color.WHITE);
            }
            c.restore();
        }}
        void drawWorldMap(Canvas c,OnlineSession online){
            if(!hints())return;
            float size=90,left=designW-size-20,top=82,cell=size/online.side;
            box(c,left-6,top-6,size+12,size+32,0xcc153d42);
            for(int z=0;z<online.side;z++)for(int x=0;x<online.side;x++){p.setColor(z*online.side+x==online.sector?0xff709c59:0xff365e51);c.drawRect(left+x*cell+1,top+z*cell+1,left+(x+1)*cell-1,top+(z+1)*cell-1,p);}
            for(OnlineSession.Player player:online.players){if(player.uid.equals(online.firebase.uid))continue;p.setColor(OnlineWorld.color(player.uid));c.drawCircle(left+(player.sector%online.side+player.x/World.W)*cell,top+(player.sector/online.side+player.z/World.D)*cell,3,p);}
            p.setColor(0xffffd779);c.drawCircle(left+world.x/(World.W*online.side)*size,top+world.z/(World.D*online.side)*size,4,p);
            center(c,"WELTKARTE",left+size/2,top+size+16,10,Color.WHITE);

        }
        int hotbarFirst(){return 1+(int)(bar.offset/56);}
        void joystick(Canvas c,float x,float y,float dx,float dy,String label){
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(0x88ffffff);c.drawCircle(x,y,68,p);p.setStyle(Paint.Style.FILL);p.setColor(0x55122d34);c.drawCircle(x,y,66,p);p.setColor(0x99ffffff);c.drawCircle(x+dx,y+dy,27,p);center(c,label,x,y+90,10,0xffe1eeee);
        }
        void button(Canvas c,float x,float y,String symbol,String label){box(c,x-29,y-29,58,58,0xaa173b43);center(c,symbol,x,y+10,31,Color.WHITE);center(c,label,x,y+44,9,Color.WHITE);}
        void liftButton(Canvas c,Machines.Rig lift,float x,int direction){
            float y=actionY-68;
            boolean enabled=!world.flying&&!drives.saving&&!lift.moving(world.machines.now)&&lift.adjacentStop(direction)>=0;
            box(c,x-31,y-26,62,52,enabled?0xffffdb76:0xcc153d42);
            int ink=enabled?0xff153d42:0xffccd8da;
            center(c,direction>0?"↑":"↓",x,y+3,25,ink);
            center(c,direction>0?"AUF":"AB",x,y+19,12,ink);
        }
        boolean liftTouch(float x,float y){
            if(Math.abs(y-(actionY-68))>26)return false;
            if(Math.abs(x-mineX)<=31)return drives.travel(-1);
            if(Math.abs(x-placeX)<=31)return drives.travel(1);
            return false;
        }
        boolean at(float x,float y,float a,float b,float radius){return Math.abs(x-a)<radius&&Math.abs(y-b)<radius;}
        @Override public boolean onTouchEvent(MotionEvent event){
            layoutHud();float s=scale,ox=offsetX,oy=offsetY;
            int action=event.getActionMasked(),index=event.getActionIndex(),id=event.getPointerId(index);float x=(event.getX(index)-ox)/s,y=(event.getY(index)-oy)/s;
            if(world.play.hide>0){
                if(action==MotionEvent.ACTION_DOWN)synchronized(world){world.play.hide=0;world.play.seeking=false;}
                clearInput();return true;
            }
            if(action==MotionEvent.ACTION_CANCEL){clearInput();return true;}
            if(activity.paused){clearInput();return true;}
            if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN){
                if(helm.exterior!=null){
                    if(x>designW-100&&y<78){clearInput();activity.menu();}
                    else if(lookId<0){lookId=id;lookX=x;lookY=y;}
                    return true;
                }
                if(x>=designW-200&&x<=designW-104&&y>=18&&y<67){
                    new PlayMenu(GameView.this).tools();
                    return true;
                }
                if(shown!=PlayActions.NONE&&x>=actionLeft&&x<=actionLeft+151&&Math.abs(y-actionY+68)<=26){
                    World current=world;
                    synchronized(current){
                        if(shown==PlayActions.choose(GameView.this,current,current.ray(6)))shown.run(GameView.this);
                        else message("Noch einmal anvisieren");
                    }
                    return true;
                }
                if(world.tracks.ride.active()){
                    if(x>designW-100&&y<78)activity.menu();
                    else if(Math.abs(x-designW/2)<=75&&y>=designH-137&&y<=designH-88){
                        World w=world;
                        synchronized(w){
                            if(w.tracks.ride.active()){
                                clearInput();w.tracks.ride.pan=w.tracks.ride.tilt=0;w.tracks.ride.camera(w);
                            }
                        }
                    }else if(lookId<0){lookId=id;lookX=x;lookY=y;}
                    return true;
                }
                if(world.boat.active){
                    if(at(x,y,mineX,actionY,33)||at(x,y,placeX,actionY,33)){
                        synchronized(world){world.boat.shift(world,x<(mineX+placeX)/2?-1:1);}
                        return true;
                    }
                    if(x>designW-100&&y<78){clearInput();activity.menu();return true;}
                    if(x<240&&y>(designH==540?250:designH/2)&&moveId<0){moveId=id;updateMove(x,y);}
                    else if(lookId<0){lookId=id;lookX=x;lookY=y;}
                    return true;
                }
                if(world.online&&hints()&&x>=designW-116&&x<=designW-14&&y>=78&&y<=198){map.open();return true;}
                if(x>=250&&x<=330&&y>=18&&y<67){clearInput();if(world.online&&activity.online!=null)activity.online.workbench();else if(world.story)activity.storyMenu();else activity.chooseMode();return true;}
                if(x>designW-100&&y<78){clearInput();activity.menu();return true;}
                if(liftTouch(x,y))return true;
                if(y>=barY&&y<=barY+58&&x>=barX&&x<barX+448&&barId<0){if(bar.selected!=world.selected)bar.reveal(world.selected);barId=id;bar.down(x-barX);return true;}
                if(x>=paletteX&&x<=paletteX+49&&y>=barY){clearInput();activity.palette();return true;}
                if(at(x,y,mineX,actionY,33)){synchronized(world){if(helm.edit(world))return true;}if(world.story&&rail.tool<0&&!drives.editing()&&!art.spraying&&mechanics.stage==0){mineId=id;mineHeld=true;}else edit(false);return true;}if(at(x,y,placeX,actionY,33)){edit(true);return true;}
                if(at(x,y,upX,flyY,34)||(world.flying||helm.flying(world))&&at(x,y,downX,flyY,34)){verticalId=id;vertical=x>(upX+downX)/2?1:-1;return true;}
                if(x<240&&y>(designH==540?250:designH/2)&&moveId<0){moveId=id;updateMove(x,y);return true;}
                if(lookId<0){lookId=id;lookX=x;lookY=y;return true;}
            }
            if(action==MotionEvent.ACTION_MOVE){for(int n=0;n<event.getPointerCount();n++){int pointer=event.getPointerId(n);float a=(event.getX(n)-ox)/s,b=(event.getY(n)-oy)/s;if(pointer==barId)bar.move(a-barX);if(pointer==moveId)updateMove(a,b);if(pointer==lookId){synchronized(inputLock){turnX+=a-lookX;turnY+=b-lookY;}lookX=a;lookY=b;}if(pointer==mineId&&!at(a,b,mineX,actionY,60)){endMining();}}}
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP){if(id==barId){int material=bar.up(x-barX);if(material>0){rail.tool=-1;art.spraying=false;synchronized(world){world.selected=material;}bar.selected=material;}barId=-1;}if(id==moveId){moveId=-1;forward=strafe=0;knobX=knobY=0;}if(id==lookId)lookId=-1;if(id==mineId){mineId=-1;endMining();}if(id==verticalId){verticalId=-1;vertical=0;}}
            if(action==MotionEvent.ACTION_UP)performClick();
            return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
        void updateMove(float x,float y){float dx=x-joyX,dy=y-joyY,n=(float)Math.sqrt(dx*dx+dy*dy);if(n>52){dx*=52/n;dy*=52/n;}knobX=dx;knobY=dy;strafe=dx/52;forward=-dy/52;}
    }
}

