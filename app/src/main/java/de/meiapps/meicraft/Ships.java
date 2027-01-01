package de.meiapps.meicraft;

import java.io.*;
import java.util.*;

/** One helm tag per vessel. Original blocks stay reserved like lift parts.
 * The helm is the common pivot for the hull, deck and passengers. */
final class Ships {
    static final int LIMIT=4096, SPAN=64, LEGACY_VOLUME=320;
    final Map<Integer,String> pending=new LinkedHashMap<>();
    // Read the bounds before collecting parts. A mast or bowsprit may lie in another tile.
    void includeTiles(List<Integer> ids,int side)throws IOException{
        for(Map.Entry<Integer,String> entry:pending.entrySet()){
            int p=entry.getKey();
            byte[] data;
            try{data=Base64.getUrlDecoder().decode(entry.getValue().substring(5));}
            catch(IllegalArgumentException ex){throw new IOException("Schiffsdaten",ex);}
            if(data.length!=41&&data.length!=53)throw new IOException("Schiffsdaten");
            int a=x(p)+data[1],c=z(p)+data[3];
            for(int id=0;id<side*side;id++){
                int u=id%side*World.W,t=id/side*World.D;
                if(u<a+(data[4]&127)&&u+World.W>a&&t<c+(data[6]&127)&&t+World.D>c&&!ids.contains(id))ids.add(id);
            }
        }
    }
    void finishLoading(World w){
        for(Map.Entry<Integer,String> entry:pending.entrySet()){
            try{update(w,entry.getKey(),entry.getValue());}
            catch(IOException incomplete){
                // Keep the original blocks visible. Never hide a partial vessel.
                w.forge.notice="Schiff am Bauplatz prüfen · Blöcke fehlen oder wurden verändert";
            }
        }
        pending.clear();
    }
    final BitSet protectedAir=new BitSet();
    static final int[][] DIR={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    final Map<Integer,Hull> all=new LinkedHashMap<>();
    boolean fullMap;
    // Recent deck transforms on the steering device. A passenger position
    // returns after two network trips, during which a fast raft travels metres.
    static final class Trail {
        final long[] time=new long[32];
        final float[] lift=new float[32],gx=new float[32],gz=new float[32];
        final float[] x=new float[32],z=new float[32],cs=new float[32],sn=new float[32];
        int helm=-1,head=-1,count;
        void sample(Hull h,long now){
            if(h==null){count=0;helm=-1;return;}
            if(helm!=h.helm){count=0;helm=h.helm;}
            if(count>0&&now>=time[head]&&now-time[head]<25)return;
            head=(head+1)%32;count=Math.min(32,count+1);
            lift[head]=h.lift;gx[head]=h.gx;gz[head]=h.gz;
            time[head]=now;x[head]=h.cx();z[head]=h.cz();cs[head]=h.cos;sn[head]=h.sin;
        }
    }
    final Trail trail=new Trail();
    static final class Rider {
        int helm=-1;
        float side,along,deckY;
        long seen;
        boolean project(Trail trail,Hull h,long stamp,long now,float a,float b,float c,float[] out){
            if(h==null||trail.helm!=h.helm||now-stamp>800||stamp>now+150){helm=-1;return false;}
            if(stamp!=seen||helm!=h.helm){
                float best=helm==h.helm?1.44f:Float.MAX_VALUE;
                boolean found=false;float u=0,v=0;
                for(int n=0;n<trail.count;n++){
                    int i=(trail.head+32-n)%32;
                    if(trail.time[i]<stamp-600||trail.time[i]>stamp+120)continue;
                    float dx=a-trail.x[i],dz=c-trail.z[i];
                    float sx=trail.cs[i]*dx-trail.sn[i]*dz,sz=trail.sn[i]*dx+trail.cs[i]*dz;
                    float error=helm==h.helm?(sx-side)*(sx-side)+(sz-along)*(sz-along):n;
                    if(error>=best)continue;
                    float height=b-trail.lift[i]-dx*trail.gx[i]-dz*trail.gz[i];
                    float px=h.cx()+h.cos*sx+h.sin*sz,pz=h.cz()-h.sin*sx+h.cos*sz;
                    if(!h.deck(px,height+h.offset(px,pz),pz))continue;
                    deckY=height;
                    found=true;best=error;u=sx;v=sz;
                }
                if(!found){helm=-1;return false;}
                side=u;along=v;seen=stamp;helm=h.helm;
            }
            out[0]=h.cx()+h.cos*side+h.sin*along;out[2]=h.cz()-h.sin*side+h.cos*along;
            if(h.road||h.air)out[1]=deckY+h.offset(out[0],out[2]);
            return true;
        }
    }
    final BitSet hidden=new BitSet();
    static void require(boolean ok,String message){if(!ok)throw new IllegalArgumentException(message);}
    static int key(int x,int y,int z){return (y<<20)|(x<<10)|z;}
    static int x(int p){return p>>10&1023;}
    static int y(int p){return p>>>20;}
    static int z(int p){return p&1023;}
    static int near(int p,int[] d){return key(x(p)+d[0],y(p)+d[1],z(p)+d[2]);}
    static boolean large(String s){return s.startsWith("mech_D")&&s.length()>6&&"ABCDEFGHIJKLMNOP".indexOf(s.charAt(6))>=0;}
    static boolean tag(String s){return large(s)||s.startsWith("mech_C")&&s.length()>6&&"ghijklmnopqrstuvwxyz0123456789-_".indexOf(s.charAt(6))>=0;}
    static Hull scan(World w,int a,int b,int c){return scan(w,a,b,c,false);}
    static Hull scan(World w,int a,int b,int c,boolean road){
        return scan(w,a,b,c,road,false);
    }
    static Hull scan(World w,int a,int b,int c,boolean road,boolean air){
        return scan(w,a,b,c,road,air,false);
    }
    static Hull scan(World w,int a,int b,int c,boolean road,boolean air,boolean helicopter){
        return scan(w,a,b,c,road,air,helicopter,false);
    }
    static Hull scan(World w,int a,int b,int c,boolean road,boolean air,boolean helicopter,boolean rocket){
        require(!rocket||air&&!road&&!helicopter,"Raketensteuerung");
        require(!helicopter||air&&!road,"Hubschrauber benötigt Flugsteuerung");
        require(w.solid(a,b,c)&&!w.home.all.containsKey(w.idx(a,b,c)),"Einen freien festen Steuerblock anvisieren");
        Hull h=new Hull(key(a,b,c));h.road=road;h.air=air;h.helicopter=helicopter;
        ArrayDeque<Integer> q=new ArrayDeque<>();q.add(h.helm);h.parts.add(h.helm);
        boolean afloat=false;
        while(!q.isEmpty()){
            int p=q.remove(),i=x(p),j=y(p),k=z(p);
            require(j>0&&i>0&&k>0&&i<w.width-1&&k<w.depth-1,"Mit Boden oder Weltrand verbunden");
            require(!w.machines.occupied(w,i,j,k)&&w.tracks.get(w,i,j,k)==null&&
                w.mechanics.at(w,i,j,k)==null&&!w.art.marks.containsKey(w.idx(i,j,k)),"Mechanik oder Markierung im Rumpf");
            for(int[] d:DIR){
                int u=i+d[0],v=j+d[1],t=k+d[2];
                if((road||helicopter||rocket)&&d[1]<0&&w.get(i,j,k)==Materials.COAL)continue;
                if(w.get(u,v,t)==10&&v<=j)afloat=true;
                if(w.solid(u,v,t)&&h.parts.add(key(u,v,t))){
                    require(h.parts.size()<=LIMIT,"Mehr als 4.096 feste Blöcke · Verbindung zu Steg oder Grund prüfen");
                    q.add(key(u,v,t));
                }
            }
        }
        if(rocket){
            h.rocket=new Rocket(w,h);
            h.rocket.checkPad(w,h);
        }else if(helicopter){
            h.configureRotor(w);
            require(h.landed(w),"Alle Kufen auf eine ebene Fläche setzen");
            require(h.fits(w),h.blockedMessage());
        }else if(air&&!road){
            int crystals=0;
            for(int p:h.parts)if(y(p)>b&&w.get(x(p),y(p),z(p))==Materials.CRYSTAL)crystals++;
            require(crystals*16>=h.parts.size(),"Über dem Steuerblock pro 16 Blöcke einen Kristall bauen");
            require(h.fits(w),"Startplatz nicht frei");
        }else if(road){
            int low=World.H,wheels=0;
            for(int p:h.parts)low=Math.min(low,y(p));
            for(int p:h.parts)if(y(p)==low){
                require(w.get(x(p),low,z(p))==Materials.COAL&&w.solid(x(p),low-1,z(p)),
                    "Unten nur Kohleräder auf ebener Straße. Bauhilfen entfernen.");
                if(air)require(Hull.paved(w.get(x(p),low-1,z(p))),"Startbahn aus Ziegeln oder poliertem Basalt bauen");
                wheels++;
            }
            require(wheels>=2,"Mindestens zwei Kohleblöcke als Räder bauen");
            require(h.thrust(w)>0,"Mindestens einen Glutstein einbauen");
            if(air)h.configurePlane(w);
            require(h.fits(w),"Straße oder Räder prüfen");
        }else require(afloat,"Kein Kontakt zum Wasser");
        h.encode();
        return h;
    }
    static float wrap(float r){return (float)Math.IEEEremainder(r,Math.PI*2);}
    static final class Hull {
        final int helm;
        boolean road,air,anchored,helicopter;
        Rocket rocket;
        boolean flight;
        boolean inRocketPath(int i,int j,int k){
            if(!flight||rocket==null)return false;
            for(int b=Math.max(1,j-rocket.rise-2);b<=j;b++)if(parts.contains(key(i,b,k)))return true;
            return false;
        }
        void rocketStep(World w,long now){
            if(until==0&&!flight)return;
            flight=now<until;
            float next=rocket.height(until-now);
            if(next==lift)return;
            boolean carry=deck(w.x,w.y,w.z);
            if(carry)w.y+=next-lift;
            lift=next;
        }
        int rotor=-1;
        static final float ROTOR_RADIUS=2.45f;
        void configureRotor(World w){
            int low=bottom(),top=low,skids=0;
            for(int p:parts){
                top=Math.max(top,y(p));
                if(y(p)==low){
                    require(w.get(x(p),low,z(p))==Materials.COAL,"Unten nur Kohleblöcke als Kufen bauen");
                    skids++;
                }
            }
            require(skids>=2,"Mindestens zwei Kohleblöcke als Kufen bauen");
            require(thrust(w)*32>=parts.size(),"Je 32 Blöcke einen Glutstein als Motor einbauen");
            for(int p:parts)if(y(p)==top&&w.get(x(p),top,z(p))==14){
                require(rotor<0,"Nur einen Eisenblock ganz oben für die Rotorachse setzen");
                rotor=p;
            }
            require(rotor>=0&&top>=y(helm)+3,"Eisenblock mindestens drei Blöcke über dem Steuerblock anbringen");
        }
        boolean landed(World w){
            int base=bottom()+Math.round(lift)-1;
            if(Math.abs(lift-Math.round(lift))>.002f)return false;
            for(int p:parts)if(y(p)==bottom()&&!ground(w,(int)Math.floor(px(p)),base,(int)Math.floor(pz(p))))return false;
            return true;
        }
        float rotorY(){return y(rotor)+lift+1.38f;}
        boolean rotorCell(int i,int j,int k){
            if(!helicopter||Math.abs(j+.5f-rotorY())>.58f)return false;
            float dx=Math.max(0,Math.abs(i+.5f-px(rotor))-.5f);
            float dz=Math.max(0,Math.abs(k+.5f-pz(rotor))-.5f);
            return dx*dx+dz*dz<=ROTOR_RADIUS*ROTOR_RADIUS;
        }
        boolean rotorFree(World w){
            int a=(int)Math.floor(px(rotor)),b=(int)Math.floor(rotorY()),c=(int)Math.floor(pz(rotor));
            for(int i=a-3;i<=a+3;i++)for(int k=c-3;k<=c+3;k++)for(int j=b-1;j<=b+1;j++){
                if(!rotorCell(i,j,k))continue;
                if(!w.contains(i,j,k)||ground(w,i,j,k)||w.machines.reserved.get(w.idx(i,j,k)))
                    return blocked("Rotor braucht Platz",i,j,k);
                for(Hull other:w.ships.all.values())if(other.helm!=helm&&
                    (other.rotorCell(i,j,k)||other.at(i+.5f,j-Math.round(other.offset(i+.5f,k+.5f)),k+.5f)))
                    return blocked("Rotor am Fahrzeug",i,j,k);
            }
            return true;
        }
        int bottom=-1,sails=-1;
        boolean plane(){return road&&air;}
        int propeller=-1;
        float takeoff;
        // A straight pair of plank wings crosses the helm. An exposed engine marks the nose.
        void configurePlane(World w){
            int a=x(helm),b=y(helm),c=z(helm);
            for(int[] d:DIR){
                if(d[1]!=0)continue;
                int dx=d[0],dz=d[2],span=0;
                for(int r=1;r<SPAN;r++){
                    int left=key(a-dz*r,b,c+dx*r),right=key(a+dz*r,b,c-dx*r);
                    if(!parts.contains(left)||!parts.contains(right)||
                        w.get(x(left),b,z(left))!=9||w.get(x(right),b,z(right))!=9)break;
                    span++;
                }
                if(span<2)continue;
                int i=a,k=c;
                while(parts.contains(key(i+dx,b,k+dz))){i+=dx;k+=dz;}
                if((i==a&&k==c)||w.get(i,b,k)!=Materials.EMBER)continue;
                propeller=key(i,b,k);
                bow=(float)Math.atan2(-dx,-dz);
                takeoff=Math.max(4f,4f*(float)Math.sqrt(parts.size()/(2f*span)));
                require(forwardLimit(w)>takeoff+.5f,"Zu schwer · mehr Glutsteine oder längere Flügel bauen");
                return;
            }
            throw new IllegalArgumentException("Je zwei Bretter links und rechts am Steuerblock und Glutstein an der Nase nötig");
        }
        boolean onRunway(World w){
            int level=bottom()+Math.round(lift)-1;
            if(Math.abs(lift-Math.round(lift))>.002f)return false;
            for(int p:parts)if(y(p)==bottom()){
                int i=(int)Math.floor(px(p)),k=(int)Math.floor(pz(p));
                if(!ground(w,i,level,k)||!paved(w.get(i,level,k)))return false;
            }
            return true;
        }
        boolean fly(World w,float dt,float control){
            if(helicopter){
                if(control<0&&landed(w))return true;
                return climb(w,dt,control)||control<0&&landed(w);
            }
            if(!plane())return climb(w,dt,control);
            if(anchored)return true;
            if(speed<takeoff){
                if(onRunway(w))return true;
                control=-Math.max(.25f,1-Math.max(0,speed)/takeoff);
            }
            if(control==0)return true;
            return climb(w,dt,control)||control<0&&onRunway(w);
        }
        int bottom(){
            if(bottom<0){bottom=World.H;for(int p:parts)bottom=Math.min(bottom,y(p));}
            return bottom;
        }
        float tailwind(World w){
            if(road||air||!Float.isFinite(bow))return 0;
            if(sails<0){
                sails=0;
                for(int p:parts)if(y(p)>bottom()+1&&w.get(x(p),y(p),z(p))==12)sails++;
            }
            float wind=(float)Math.cos(yaw+bow-w.weather.drift*6.2831853f);
            return Math.min(3,sails*.12f)*Math.max(0,wind)*(.7f+.3f*w.weather.cloud);
        }
        Set<Integer> parts=new LinkedHashSet<>();
        // Confirmed pose is kept separate from the on-screen pose, including on the pilot's device.
        float dx,dz,angle,ox,oz,yaw,cos=1,sin,speed,bow=Float.NaN;
        int pilot;
        long until;
        String original;
        byte[] layout;
        int[] surface;
        byte[] faces;
        // The layout is immutable after the helm is registered.
        void prepareSurface(World w){
            if(surface!=null)return;
            int[] visible=new int[parts.size()];byte[] masks=new byte[parts.size()];int count=0;
            for(int p:parts){
                int mask=0;
                for(int face=0;face<6;face++){
                    int q=near(p,DIR[face]);
                    if(!parts.contains(q)||Materials.glass(w.get(x(q),y(q),z(q))))mask|=1<<face;
                }
                if(mask!=0||p==helm){visible[count]=p;masks[count++]=(byte)mask;}
            }
            surface=Arrays.copyOf(visible,count);faces=Arrays.copyOf(masks,count);
        }
        float blend;
        // The existing 32-bit pilot field carries a short presence identifier and
        // two deck offsets (1/24 block). Ownership still uses the entire token.
        int pilotToken(String uid,float a,float c){
            int i=Math.round((localX(a,c)-x(helm)-.5f)*24)+64;
            int k=Math.round((localZ(a,c)-z(helm)-.5f)*24)+64;
            return (uid.hashCode()<<14)|(i<<7)|k;
        }
        boolean pilotMatches(String uid){return pilot!=0&&(pilot>>>14)==((uid.hashCode()<<14)>>>14);}
        float seatX(){return ((pilot>>7&127)-64)/24f;}
        float seatZ(){return ((pilot&127)-64)/24f;}
        float liveX,liveZ,liveAngle,liveBlend;
        long liveTime;
        boolean preview(String uid,long stamp,long now,float a,float b,float c,float heading){
            if(air||!pilotMatches(uid)||!Float.isFinite(bow)||now>=until||stamp<=liveTime||
                stamp<until-8100||now-stamp>=450||stamp>now+150||Math.abs(b-y(helm)-2.6f-offset(a,c))>1.2f)return false;
            float r=wrap(heading-bow),cs=(float)Math.cos(r),sn=(float)Math.sin(r);
            float nx=a-x(helm)-.5f-cs*seatX()-sn*seatZ(),nz=c-z(helm)-.5f+sn*seatX()-cs*seatZ();
            if(!(Math.hypot(nx-dx,nz-dz)<=9)||Math.abs(wrap(r-angle))>1.3f)return false;
            liveX=nx;liveZ=nz;liveAngle=r;liveTime=stamp;liveBlend=.115f;
            return true;
        }
        void follow(World w,float dt,long now){
            if(liveTime>0&&now<until&&now-liveTime<450){
                if(liveBlend<=0)return;
                float f=Math.min(1,dt/liveBlend);
                if(move(w,ox+(liveX-ox)*f,oz+(liveZ-oz)*f,yaw+wrap(liveAngle-yaw)*f,true)){
                    liveBlend=Math.max(0,liveBlend-dt);return;
                }
            }
            if(liveTime>0){liveTime=0;blend=.18f;}
            if(blend<=0)return;
            float f=Math.min(1,dt/blend);
            move(w,ox+(dx-ox)*f,oz+(dz-oz)*f,yaw+wrap(angle-yaw)*f,false);
            blend=Math.max(0,blend-dt);
        }
        boolean straightening;
        int bankX,bankZ;
        float reach;
        Hull(int helm){this.helm=helm;}
        void pose(float a,float b,float r){
            ox=a;oz=b;yaw=wrap(r);cos=(float)Math.cos(yaw);sin=(float)Math.sin(yaw);
        }
        float cx(){return x(helm)+.5f+ox;}
        float cz(){return z(helm)+.5f+oz;}
        float px(int p){return cx()+cos*(x(p)-x(helm))+sin*(z(p)-z(helm));}
        float pz(int p){return cz()-sin*(x(p)-x(helm))+cos*(z(p)-z(helm));}
        float localX(float a,float c){return x(helm)+.5f+cos*(a-cx())-sin*(c-cz());}
        float localZ(float a,float c){return z(helm)+.5f+sin*(a-cx())+cos*(c-cz());}
        boolean at(float a,int b,float c){
            return parts.contains(key((int)Math.floor(localX(a,c)),b,(int)Math.floor(localZ(a,c))));
        }
        Hull copy(){
            Hull h=new Hull(helm);h.parts=parts;h.layout=layout;h.road=road;h.air=air;h.anchored=anchored;h.bottom=bottom;h.sails=sails;h.propeller=propeller;h.takeoff=takeoff;h.helicopter=helicopter;h.rotor=rotor;h.rocket=rocket;
            h.plane(lift,gx,gz);h.confirmPlane();h.pose(ox,oz,yaw);h.dx=ox;h.dz=oz;h.angle=yaw;h.bow=bow;
            h.pilot=pilot;h.until=until;return h;
        }
        boolean wet(World w,int p){
            float a=px(p),c=pz(p);
            for(int[] d:DIR){
                if(parts.contains(near(p,d)))continue;
                int u=(int)Math.floor(a+cos*d[0]+sin*d[2]),t=(int)Math.floor(c-sin*d[0]+cos*d[2]);
                if(w.get(u,y(p)+d[1],t)==10)return true;
            }
            return false;
        }
        boolean activeMotor(World w,int p){return w.get(x(p),y(p),z(p))==Materials.EMBER&&(road||air||wet(w,p));}
        int thrust(World w){
            int n=0;for(int p:parts)if(activeMotor(w,p)&&++n==12)break;
            return n;
        }
        // Separating axes of the ship cell and the world cell.
        boolean overlaps(float a,float c,float half){
            float r=.4999f+half*(Math.abs(cos)+Math.abs(sin));
            return Math.abs(a*cos-c*sin)<r&&Math.abs(a*sin+c*cos)<r;
        }
        // One block per metre. At 100 blocks a motor still adds 1 m/s.
        float forwardLimit(World w){
            float power=thrust(w)/(float)Math.sqrt(parts.size());
            if(helicopter)return Math.min(12f,34f*power);
            if(plane())return Math.min(20f,36f*power);
            if(air)return Math.min(10f,16f*power);
            return road?Math.min(18f,26f*power):2f+Math.min(12f,10f*power)+tailwind(w);
        }
        String obstruction;
        int obstructionX,obstructionY,obstructionZ;
        boolean blocked(String reason,int i,int j,int k){
            obstruction=reason;obstructionX=i;obstructionY=j;obstructionZ=k;return false;
        }
        String blockedMessage(){
            String where=obstructionY<0?"":" · X "+obstructionX+" Y "+obstructionY+" Z "+obstructionZ;
            return "Blockiert · "+obstruction+where;
        }
        String stopDetail(World w,String action){
            byte[] size=shape();
            boolean water=false;
            for(int p:parts)if(wet(w,p)){water=true;break;}
            return action+" · "+blockedMessage()+" · "+parts.size()+" Blöcke ("+size[4]+"×"+size[6]+"×"+size[5]+")"+
                " · Steuer X "+(int)Math.floor(cx())+" Y "+y(helm)+" Z "+(int)Math.floor(cz())+
                " · Drehung "+Math.round(Math.toDegrees(yaw))+"° · Wasser "+(water?"ja":"nein")+
                " · aktive Motoren "+thrust(w)+" · Fußhöhe "+(w.y-1.6f);
        }
        // Test both local frames, including a corner crossing another vehicle at an angle.
        boolean touches(Hull other,float a,int b,float c){
            float u=other.localX(a,c),v=other.localZ(a,c);
            float cs=cos*other.cos+sin*other.sin,sn=sin*other.cos-cos*other.sin;
            float radius=.4998f*(1+Math.abs(cs)+Math.abs(sn));
            for(int i=(int)Math.floor(u-1);i<=Math.floor(u+1);i++)
                for(int j=(int)Math.floor(v-1);j<=Math.floor(v+1);j++){
                    float dx=i+.5f-u,dz=j+.5f-v;
                    if(Math.abs(dx)<radius&&Math.abs(dz)<radius&&Math.abs(dx*cs-dz*sn)<radius&&
                        Math.abs(dx*sn+dz*cs)<radius&&other.parts.contains(key(i,b-Math.round(other.offset(a,c)),j)))return true;
                }
            return false;
        }
        // Vertical offsets are measured from the original build site. The three
        // coefficients describe the common deck plane in world coordinates.
        float lift,gx,gz,targetLift,targetGX,targetGZ;
        float offset(float a,float c){return lift+gx*(a-cx())+gz*(c-cz());}
        void plane(float height,float xSlope,float zSlope){
            lift=height;gx=xSlope;gz=zSlope;
        }
        void confirmPlane(){targetLift=lift;targetGX=gx;targetGZ=gz;}
        static boolean paved(int type){return type==7||type==Materials.POLISHED;}
        boolean ground(World w,int i,int j,int k){
            return w.contains(i,j,k)&&w.solid(i,j,k)&&!w.ships.hidden.get(w.idx(i,j,k))&&
                !parts.contains(key(i,j,k))&&!w.machines.reserved.get(w.idx(i,j,k));
        }
        // Look only one step above or below the current axle. The next
        // higher road also needs a landing, so a wall isn't a ramp.
        int surfaceAt(World w,int i,int j,int k){
            if(ground(w,i,j+1,k)){
                if(!paved(w.get(i,j+1,k))||ground(w,i,j+2,k))return -1;
                return j+1;
            }
            if(ground(w,i,j,k))return j;
            return ground(w,i,j-1,k)&&paved(w.get(i,j-1,k))?j-1:-1;
        }
        int neighbor(World w,int i,int j,int k,int di,int dk){
            int other=surfaceAt(w,i+di,j,k+dk);
            if(other<0||other==j||!paved(w.get(i,j,k))||!paved(w.get(i+di,other,k+dk)))return j;
            return other;
        }
        int[] wheels;
        float[] heights;
        boolean alignRoad(World w){
            if(wheels==null){
                int n=0;
                for(int p:parts)if(y(p)==bottom())n++;
                wheels=new int[n];heights=new float[n];
                for(int p:parts)if(y(p)==bottom())wheels[--n]=p;
            }
            // Fit a plane to the wheel contacts. For a single axle use the
            // minimum tilt along that axle instead of inventing a pitch.
            double sx=0,sz=0,sy=0,xx=0,zz=0,xz=0,xy=0,zy=0;
            int n=wheels.length,base=bottom()-1;
            for(int t=0;t<n;t++){
                int p=wheels[t];
                float a=px(p),c=pz(p),dx=a-cx(),dz=c-cz();
                int i=(int)Math.floor(a),k=(int)Math.floor(c),ref=base+Math.round(offset(a,c));
                int j=surfaceAt(w,i,ref,k);
                if(j<0)return blocked("Rad ohne Straße",i,ref,k);
                float rx=a-i-.5f,rz=c-k-.5f;
                int di=rx<0?-1:1,dk=rz<0?-1:1;
                float height=j-base;
                if(paved(w.get(i,j,k))){
                    int u=neighbor(w,i,j,k,di,0),v=neighbor(w,i,j,k,0,dk);
                    int corner=neighbor(w,i,j,k,di,dk);
                    float fx=Math.abs(rx),fz=Math.abs(rz);
                    height+=(u-j)*fx*(1-fz)+(v-j)*fz*(1-fx)+(corner-j)*fx*fz;
                }
                heights[t]=height;
                sx+=dx;sz+=dz;sy+=height;xx+=dx*dx;zz+=dz*dz;xz+=dx*dz;xy+=dx*height;zy+=dz*height;
            }
            if(n<2)return blocked("Räder fehlen",0,-1,0);
            xx-=sx*sx/n;zz-=sz*sz/n;xz-=sx*sz/n;xy-=sx*sy/n;zy-=sz*sy/n;
            double det=xx*zz-xz*xz;
            boolean line=det<1e-5*(xx+zz)*(xx+zz);
            float xSlope=(float)(line?xy/(xx+zz):(xy*zz-zy*xz)/det);
            float zSlope=(float)(line?zy/(xx+zz):(zy*xx-xy*xz)/det);
            float h=(float)((sy-xSlope*sx-zSlope*sz)/n);
            if(!Float.isFinite(h)||xSlope*xSlope+zSlope*zSlope>.26f)
                return blocked("Straße zu steil",0,-1,0);
            for(int t=0;t<n;t++){
                int p=wheels[t];
                float y=h+xSlope*(px(p)-cx())+zSlope*(pz(p)-cz());
                if(Math.abs(y-heights[t])>.65f)return blocked("Straße zu uneben",(int)px(p),base+Math.round(y),(int)pz(p));
            }
            plane(h,xSlope,zSlope);
            return true;
        }
        boolean fits(World w){
            if(helicopter&&!rotorFree(w))return false;
            if(road&&!air&&!alignRoad(w))return false;
            bankX=bankZ=0;
            if(w.online&&!w.ships.fullMap&&Math.hypot(ox,oz)>56)return blocked("Zu weit vom Bauplatz",0,-1,0);
            boolean water=false;
            float radius=.5f*(Math.abs(cos)+Math.abs(sin))-.0001f;
            for(int p:parts){
                float a=px(p),c=pz(p),level=y(p)+offset(a,c);
                int b=air?(int)Math.floor(level+.0001f):Math.round(level);
                if(level<0||level+1>World.H)return blocked("Höhengrenze",(int)a,b,(int)c);
                for(int u=(int)Math.floor(a-radius);u<=Math.floor(a+radius);u++)
                    for(int t=(int)Math.floor(c-radius);t<=Math.floor(c+radius);t++){
                        if(!overlaps(u+.5f-a,t+.5f-c,.5f))continue;
                        if(u<=0||t<=0||u>=w.width-1||t>=w.depth-1)return blocked("Weltrand",u,b,t);
                        int k=w.idx(u,b,t),block=w.get(u,b,t);
                        for(Hull other:w.ships.all.values())if(other.helm!=helm&&other.helicopter&&
                            (other.rotorCell(u,b,t)||air&&level>b+.0001f&&other.rotorCell(u,b+1,t)))
                            return blocked("Rotor",u,b,t);
                        for(Hull other:w.ships.all.values())if(other.helm!=helm&&other.inRocketPath(u,b,t))
                            return blocked("Raketenstart",u,b,t);
                        if(air&&level>b+.0001f){
                            int high=b+1;
                            if(high>=World.H||ground(w,u,high,t)||w.machines.reserved.get(w.idx(u,high,t)))
                                return blocked("Hindernis über dem Deck",u,high,t);
                            for(Hull other:w.ships.all.values())if(other.helm!=helm&&touches(other,a,high,c))
                                return blocked("Anderes Fahrzeug",u,high,t);
                        }
                        if(road&&!air){
                            int high=(int)Math.ceil(level-.001f);
                            if(high>b&&(high>=World.H||ground(w,u,high,t)||w.machines.reserved.get(w.idx(u,high,t))))
                                return blocked("Durchfahrt zu niedrig",u,high,t);
                            if(y(p)==bottom()&&paved(block)&&ground(w,u,b,t)&&
                                !ground(w,u,b+1,t)&&level>=b-.501f)block=0;
                        }
                        if(w.machines.reserved.get(k))return blocked("Mechanik",u,b,t);
                        // A second vessel may already have left its stored building site.
                        if(block!=0&&block!=10&&!parts.contains(key(u,b,t))&&!w.ships.hidden.get(k)){
                            float sx=a-u-.5f,sz=c-t-.5f;
                            if(Math.abs(sx)>Math.abs(sz))bankX=sx>0?1:-1;
                            else bankZ=sz>0?1:-1;
                            return blocked(World.NAMES[block],u,b,t);
                        }
                        if(block==10||w.get(u,b-1,t)==10)water=true;
                    }
                if(!air&&!road&&!water&&wet(w,p))water=true;
                if(!w.ships.all.isEmpty())for(Hull other:w.ships.all.values())if(other.helm!=helm&&touches(other,a,b,c))return blocked(other.road?"Anderes Fahrzeug":"Anderes Schiff",(int)a,b,(int)c);
            }
            return air||road||water||blocked("Kein Wasserkontakt",0,-1,0);
        }
        // Called after aboard() has established deck contact. Use the same
        // interpolated deck height for the HUD and for the actual takeover.
        boolean nearHelm(World w){
            return Math.hypot(w.x-cx(),w.z-cz())<=2.25&&
                Math.abs(w.y-2.6f-y(helm)-offset(w.x,w.z))<=1.1;
        }
        boolean deck(float a,float b,float c){
            float feet=b-1.6f-offset(a,c);
            int top=Math.round(feet);
            return Math.abs(feet-top)<.075f&&at(a,top-1,c);
        }
        boolean hit(float a,float b,float c){
            b-=offset(a,c);
            float i=localX(a,c),k=localZ(a,c);
            for(int u=(int)Math.floor(i-.28f);u<=Math.floor(i+.28f);u++)
                for(int j=(int)Math.floor(b-1.6f);j<=Math.floor(b+.15f);j++)
                    for(int t=(int)Math.floor(k-.28f);t<=Math.floor(k+.28f);t++)
                        if(parts.contains(key(u,j,t)))return true;
            return false;
        }
        // Rotate a standing passenger about the same pivot as the deck.
        boolean move(World w,float a,float b,float r,boolean validate){
            return move(w,a,b,r,validate,lift);
        }
        boolean climb(World w,float dt,float direction){
            if(!air||anchored||direction==0)return true;
            float distance=direction*dt*3;
            int steps=Math.max(1,(int)Math.ceil(Math.abs(distance)*5));
            for(int i=0;i<steps;i++){
                float next=lift+distance/steps;
                if(!move(w,ox,oz,yaw,true,next)){
                    // Finish the last fraction of a block flush with the landing surface.
                    float edge=direction<0?(float)Math.floor(lift):(float)Math.ceil(lift);
                    if(Math.abs(lift-edge)<=.201f)move(w,ox,oz,yaw,true,edge);
                    return false;
                }
            }
            return true;
        }
        private boolean move(World w,float a,float b,float r,boolean validate,float height){
            boolean carry=deck(w.x,w.y,w.z);
            float oldX=ox,oldZ=oz,oldYaw=yaw,rx=w.x-cx(),rz=w.z-cz();
            float oldH=lift,oldGX=gx,oldGZ=gz,oldFloor=offset(w.x,w.z);
            float turn=wrap(r-yaw);
            pose(a,b,r);
            if(air)lift=height;
            if(validate&&!fits(w)){pose(oldX,oldZ,oldYaw);plane(oldH,oldGX,oldGZ);return false;}
            if(!validate&&(road||air)){
                float total=(float)Math.hypot(dx-oldX,dz-oldZ);
                float f=total<.0001f?1:Math.min(1,(float)Math.hypot(a-oldX,b-oldZ)/total);
                plane(lift+(targetLift-lift)*f,gx+(targetGX-gx)*f,gz+(targetGZ-gz)*f);
            }
            if(carry){
                float cs=(float)Math.cos(turn),sn=(float)Math.sin(turn);
                float nx=cx()+cs*rx+sn*rz,nz=cz()-sn*rx+cs*rz;
                // deck() already established support within 0.075 blocks. A foot just
                // below the surface would otherwise collide with its own floor in every direction.
                float eye=Math.max(w.y-oldFloor,Math.round(w.y-oldFloor-1.6f)+1.601f)+offset(nx,nz);
                if(!w.collides(nx,eye,nz)){w.x=nx;w.y=eye;w.z=nz;w.yaw=wrap(w.yaw+turn);}
                else if(validate){
                    pose(oldX,oldZ,oldYaw);plane(oldH,oldGX,oldGZ);
                    return blocked("Am Steuer Platz machen",(int)nx,(int)eye,(int)nz);
                }
            }
            if(hit(w.x,w.y,w.z))w.machines.escape(w);
            return true;
        }
        // Keep full steering lock, but give a thumb more room for small corrections.
        static float rudder(float stick){
            float a=Math.abs(stick);
            if(a<=.12f)return 0;
            if(a>=.65f)return stick;
            return stick*(a-.12f)/.53f;
        }
        // If a corner catches, keep the free component of the requested motion.
        // A blocked turn must not cancel an otherwise valid path.
        boolean coast(World w,float vx,float vz,float r){
            if(vx==0&&vz==0)return false;
            if(r!=yaw){
                // If only the swing of the stern is blocked, continue on the old heading.
                float distance=Math.copySign((float)Math.hypot(vx,vz),speed);
                vx=-(float)Math.sin(yaw+bow)*distance;vz=-(float)Math.cos(yaw+bow)*distance;
                if(move(w,ox+vx,oz+vz,yaw,true))return true;
            }
            if(Math.abs(vx)>Math.abs(vz)){
                if(move(w,ox+vx,oz,yaw,true))return true;
                return Math.abs(vz)>.1f*Math.abs(vx)&&move(w,ox,oz+vz,yaw,true);
            }
            if(move(w,ox,oz+vz,yaw,true))return true;
            return Math.abs(vx)>.1f*Math.abs(vz)&&move(w,ox+vx,oz,yaw,true);
        }
        // The hull can pivot off a bank when the opposite side has room.
        // Bound both the angular step and the shift by the outermost corner's travel.
        boolean pivot(World w,float delta,float step){
            if(bankX==0&&bankZ==0)return false;
            if(reach==0){
                for(int p:parts)reach=Math.max(reach,(float)Math.hypot(
                    Math.abs(x(p)-x(helm))+.5,Math.abs(z(p)-z(helm))+.5));
            }
            float shift=Math.min(2.5f*step,Math.abs(delta)*reach);
            float r=yaw+Math.copySign(shift/reach,delta);
            return move(w,ox+bankX*shift,oz+bankZ*shift,r,true);
        }
        boolean drive(World w,float dt,float forward,float steer,float swipe){
            if(anchored){speed=0;return blocked(road?"Parkbremse":"Anker",0,-1,0);}
            // Fine throttle up to half stick, then blend to the normal motor limit.
            float throttle=forward;
            if(forward>0&&forward<1)throttle=forward*(.35f+.65f*forward);
            float goal=air&&thrust(w)==0?0:throttle*(forward<0?2:forwardLimit(w));
            float turn=swipe-rudder(steer)*dt*1.65f;
            int steps=Math.max(1,(int)Math.ceil(Math.max(dt/.012f,Math.abs(turn)*100)));
            float step=dt/steps;
            boolean clear=true;
            if(turn!=0||forward==0)straightening=false;
            for(int i=0;i<steps;i++){
                boolean braking=speed*goal<0||Math.abs(speed)>Math.abs(goal);
                float change=step*(braking?(helicopter?32:16):7);
                speed+=Math.max(-change,Math.min(change,goal-speed));
                float r=yaw+turn/steps;
                if(straightening){
                    float error=(float)Math.IEEEremainder(yaw,Math.PI/2);
                    if(Math.abs(error)<=step*.8f)straightening=false;
                    r=yaw-Math.copySign(Math.min(Math.abs(error),step*.8f),error);
                }
                float course=r+bow;
                float vx=-(float)Math.sin(course)*speed*step,vz=-(float)Math.cos(course)*speed*step;
                if(move(w,ox+vx,oz+vz,r,true))continue;
                // At a shallow angle, straighten a little against a grid-aligned bank.
                if(turn==0&&speed!=0&&forward!=0){
                    float error=(float)Math.IEEEremainder(yaw,Math.PI/2);
                    if(Math.abs(error)<.14f&&Math.abs(error)>.00001f){
                        float aligned=yaw-Math.copySign(Math.min(Math.abs(error),step*.8f),error);
                        straightening=true;
                        if(move(w,ox+vx,oz+vz,aligned,true)||move(w,ox,oz,aligned,true))continue;
                        straightening=false;
                    }
                }
                if(coast(w,vx,vz,r)){
                    speed=Math.copySign(Math.min(Math.abs(speed),2f),speed);
                    continue;
                }
                speed=0;
                if(turn!=0&&(move(w,ox,oz,r,true)||pivot(w,turn/steps,step)))continue;
                clear=false;break;
            }
            return clear;
        }
        // A large ship keeps its original blocks in the world. Store their bounds,
        // count and checksum instead of sending thousands of empty cells per turn.
        byte[] shape(){
            if(layout!=null)return layout;
            int a=999,b=999,c=999,u=0,v=0,t=0;
            for(int p:parts){
                a=Math.min(a,x(p));b=Math.min(b,y(p));c=Math.min(c,z(p));
                u=Math.max(u,x(p));v=Math.max(v,y(p));t=Math.max(t,z(p));
            }
            int l=u-a+1,m=v-b+1,n=t-c+1;
            require(l<=SPAN&&n<=SPAN&&m<World.H&&parts.size()<=LIMIT,
                "Schiff "+l+" × "+n+" × "+m+" · höchstens 64 Blöcke lang und breit");
            boolean wide=rocket!=null||helicopter||plane()||l>24||m>16||n>24||l*m*n>LEGACY_VOLUME;
            byte[] mask=new byte[(l*m*n+7)/8];
            for(int p:parts){int i=((y(p)-b)*n+z(p)-c)*l+x(p)-a;mask[i/8]|=1<<(i%8);}
            java.nio.ByteBuffer buf=java.nio.ByteBuffer.allocate(7+(wide?6:mask.length));
            buf.put((byte)(wide?12:11)).put((byte)(a-x(helm))).put((byte)(b-y(helm))).put((byte)(c-z(helm)));
            buf.put((byte)l).put((byte)m).put((byte)n);
            if(wide){
                java.util.zip.CRC32 crc=new java.util.zip.CRC32();crc.update(mask);
                buf.putShort((short)parts.size()).putInt((int)crc.getValue());
            }else buf.put(mask);
            return layout=buf.array();
        }
        String encode(){
            byte[] data=shape();
            boolean tilted=air||road&&(lift!=0||gx!=0||gz!=0);
            java.nio.ByteBuffer buf=java.nio.ByteBuffer.allocate(28+data.length+(tilted?12:0));
            buf.put(data,0,7).putFloat(dx).putFloat(dz).putFloat(angle).putFloat(bow);
            buf.putInt(pilot).putLong(until).put(data,7,data.length-7);
            // The low seven bits hold dimensions up to 64. Geometry checksums stay unchanged.
            if(tilted)buf.putFloat(rocket==null?lift:0).putFloat(gx).putFloat(gz);
            if(air)buf.put(6,(byte)(data[6]|128));
            if(road||rocket!=null)buf.put(4,(byte)(data[4]|128));
            // The world is 48 blocks high, so bit 6 of the height is free.
            // In v12 the rotor bit together with the road bit denotes a rocket.
            if(helicopter||rocket!=null||anchored)buf.put(5,(byte)(data[5]|(helicopter||rocket!=null?64:0)|(anchored?128:0)));
            return "mech_"+Base64.getUrlEncoder().withoutPadding().encodeToString(buf.array());
        }
    }
    static void restore(World w,Hull h,int a,int b,int c,int l,int m,int n,int count){
        require(count>0&&count<=LIMIT&&w.solid(x(h.helm),y(h.helm),z(h.helm)),"Steuerblock fehlt");
        ArrayDeque<Integer> queue=new ArrayDeque<>();queue.add(h.helm);h.parts.add(h.helm);
        while(!queue.isEmpty()){
            int p=queue.remove();
            for(int[] d:DIR){
                int i=x(p)+d[0],j=y(p)+d[1],k=z(p)+d[2];
                if(i<a||j<b||k<c||i>=a+l||j>=b+m||k>=c+n||!w.solid(i,j,k))continue;
                int q=key(i,j,k);
                if(h.parts.add(q)){
                    require(h.parts.size()<=count,"Bauplatz verändert");
                    queue.add(q);
                }
            }
        }
        require(h.parts.size()==count,"Schiff noch nicht vollständig geladen");
    }
    static byte[] layoutOf(java.nio.ByteBuffer buf){
        byte[] layout=Arrays.copyOf(buf.array(),13);
        layout[4]&=127;layout[5]&=63;layout[6]&=127;
        System.arraycopy(buf.array(),35,layout,7,6);return layout;
    }
    static Hull decode(World w,int helm,String value)throws IOException{
        try{
            require(value.length()<=145&&tag(value),"Schiff");
            java.nio.ByteBuffer buf=java.nio.ByteBuffer.wrap(Base64.getUrlDecoder().decode(value.substring(5)));
            int version=buf.get();
            require(version==10||version==11||version==12,"Version");
            int a=x(helm)+buf.get(),b=y(helm)+buf.get(),c=z(helm)+buf.get();
            int l=buf.get(),m=buf.get(),n=buf.get();
            boolean road=l<0,anchored=m<0,air=n<0;
            if(air){require(version>=11,"Fluggerät");n&=127;}
            boolean helicopter=version==12&&(m&64)!=0;
            boolean rocket=helicopter&&road;
            if(rocket)road=false;
            require(!helicopter||air,"Rotorkennung");
            if(version!=10){l&=127;m&=helicopter?63:127;}
            require(l>0&&m>0&&n>0&&l<=SPAN&&m<World.H&&n<=SPAN&&b>0&&w.contains(a,b,c)&&w.contains(a+l-1,b+m-1,c+n-1)&&(version==12||l*m*n<=LEGACY_VOLUME),"Größe");
            Hull h=new Hull(helm);h.original=value;h.helicopter=helicopter&&!rocket;h.road=road;h.air=air;h.anchored=anchored;
            if(version==10){h.dx=buf.getShort();h.dz=buf.getShort();}
            else{
                h.dx=buf.getFloat();h.dz=buf.getFloat();h.angle=buf.getFloat();h.bow=buf.getFloat();
                require(Float.isFinite(h.angle)&&!Float.isInfinite(h.bow),"Winkel");
            }
            h.pose(h.dx,h.dz,h.angle);h.pilot=buf.getInt();h.until=buf.getLong();
            int bytes=version==12?6:(l*m*n+7)/8;
            if((road||air)&&version>=11&&buf.remaining()==bytes+12){
                buf.limit(buf.limit()-12);
                java.nio.ByteBuffer tail=java.nio.ByteBuffer.wrap(buf.array(),buf.limit(),12);
                h.plane(tail.getFloat(),tail.getFloat(),tail.getFloat());
                require(Math.abs(h.lift)<World.H&&h.gx*h.gx+h.gz*h.gz<=.26f,"Straßenhöhe");
                if(air)require(h.gx==0&&h.gz==0&&b+h.lift>=0&&b+m+h.lift<=World.H,"Flughöhe");
                h.confirmPlane();
            }
            if(version==12){
                require(buf.remaining()==6,"Schiffsgröße");
                int count=buf.getShort()&65535;
                Hull prior=w.ships.all.get(helm);
                if(prior!=null&&prior.shape()[0]==12&&Arrays.equals(prior.layout,layoutOf(buf))){
                    h.parts=prior.parts;h.layout=prior.layout;
                    h.surface=prior.surface;h.faces=prior.faces;
                }else restore(w,h,a,b,c,l,m,n,count);
                for(int p:h.parts)require(h.px(p)>=0&&h.pz(p)>=0&&h.px(p)<w.width&&h.pz(p)<w.depth,"Position");
                if(rocket){
                    require(!anchored&&h.dx==0&&h.dz==0&&h.angle==0&&h.lift==0&&h.pilot==0&&h.until>=0&&h.until<10000000000000L,"Raketenposition");
                    h.rocket=new Rocket(w,h);
                }
                if(h.helicopter)h.configureRotor(w);
                if(h.plane())h.configurePlane(w);
                require(value.equals(h.encode()),"Bauplatz verändert");
                return h;
            }
            byte[] mask=new byte[(l*m*n+7)/8];buf.get(mask);
            require(buf.remaining()==(version==10?mask.length:0),"Länge");
            for(int i=0;i<l*m*n;i++)if((mask[i/8]&(1<<(i%8)))!=0){
                int u=a+i%l,v=b+i/(n*l),t=c+i/l%n,p=key(u,v,t);
                require(v>0&&w.contains(u,v,t)&&h.px(p)>=0&&h.pz(p)>=0&&h.px(p)<w.width&&h.pz(p)<w.depth,"Position");
                h.parts.add(p);
            }
            require(h.parts.contains(helm),"Steuerblock");
            Set<Integer> left=new HashSet<>(h.parts);left.remove(helm);
            ArrayDeque<Integer> q=new ArrayDeque<>();q.add(helm);
            while(!q.isEmpty()){int p=q.remove();for(int[] d:DIR)if(left.remove(near(p,d)))q.add(near(p,d));}
            require(left.isEmpty(),"Rumpf");
            if(h.plane())h.configurePlane(w);
            if(version==11)require(value.equals(h.encode()),"Kodierung");
            return h;
        }catch(RuntimeException e){throw new IOException("Ungültiges Schiff",e);}
    }
    void update(World w,int helm,String value)throws IOException{
        Hull old=all.get(helm);
        if(!tag(value)&&old==null)return;
        if(old!=null&&value.equals(old.original))return;
        Hull next=tag(value)?decode(w,helm,value):null;
        if(next!=null&&old!=null){
            if(!next.anchored&&next.pilot==old.pilot&&old.liveTime>=next.until-8000&&old.liveTime>0){
                next.liveTime=old.liveTime;next.liveX=old.liveX;next.liveZ=old.liveZ;
                next.liveAngle=old.liveAngle;next.liveBlend=old.liveBlend;
            }
            next.plane(old.lift,old.gx,old.gz);next.pose(old.ox,old.oz,old.yaw);next.speed=next.anchored?0:old.speed;next.straightening=old.straightening;
            next.blend=.20f;
        }
        if(next==null)all.remove(helm);else all.put(helm,next);
        if(old==null||next==null||!next.parts.equals(old.parts)){
            hidden.clear();protectedAir.clear();
            for(Hull h:all.values())if(h.shape()[0]==12){
                for(int p:h.parts)for(int[] d:DIR){
                    int q=near(p,d);
                    if(w.contains(x(q),y(q),z(q))&&!w.solid(x(q),y(q),z(q)))
                        protectedAir.set(w.idx(x(q),y(q),z(q)));
                }
            }
            for(Hull h:all.values())for(int p:h.parts)hidden.set(w.idx(x(p),y(p),z(p)));
            w.machines.dirty=true;w.machines.rebuild(w);
        }
    }
    boolean occupied(World w,int i,int j,int k){
        if(all.isEmpty())return false;
        if(w.contains(i,j,k)&&(hidden.get(w.idx(i,j,k))||protectedAir.get(w.idx(i,j,k))))return true;
        for(Hull h:all.values())if(h.inRocketPath(i,j,k)||h.rotorCell(i,j,k)||h.at(i+.5f,j-Math.round(h.offset(i+.5f,k+.5f)),k+.5f))return true;
        return false;
    }
    boolean collides(float a,float b,float c){
        for(Hull h:all.values())if(h.hit(a,b,c))return true;
        return false;
    }
    Hull aboard(World w){
        for(Hull h:all.values())if(h.deck(w.x,w.y,w.z))return h;return null;
    }
    void step(World w,float dt,int local){
        step(w,dt,local,System.currentTimeMillis());
    }
    void step(World w,float dt,int local,long now){
        for(Hull h:all.values()){
            if(h.rocket!=null)h.rocketStep(w,now);
            else if(h.helm!=local)h.follow(w,dt,now);
        }
    }
    void write(DataOutputStream out)throws IOException{
        out.writeInt(all.size());
        for(Hull h:all.values()){
            Hull saved=h.copy();
            if(saved.rocket!=null)saved.until=0;
            out.writeInt(h.helm);out.writeUTF(saved.encode());
        }
    }
    void read(DataInputStream in,World w)throws IOException{
        int count=in.readInt();if(count<0||count>4096)throw new IOException("Schiffslimit");
        while(count-->0){
            int p=in.readInt();String s=in.readUTF();Hull h=decode(w,p,s);
            for(int q:h.parts)if(!w.solid(x(q),y(q),z(q))||hidden.get(w.idx(x(q),y(q),z(q))))
                throw new IOException("Rumpf beschädigt");
            update(w,p,s);
        }
    }
}
