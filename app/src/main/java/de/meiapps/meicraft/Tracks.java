package de.meiapps.meicraft;

import java.io.*;
import java.util.*;

/** One rail per support. Adjacent pieces share their end point even across a step. */
final class Tracks {
    static final int RAIL=0,POWER=1,BRAKE=2,STATION=3,SWITCH=4,JUMP=5,LIFT=6,BANK=7,LOOP8=8,LOOP12=9,LOOP16=10,DROP=11;
    static final String[] NAMES={"Schiene","Antrieb","Bremse","Station","Weiche","Sprungschanze","Kettenlift","Steilkurve","Looping 8","Looping 12","Looping 16","Senkrechte Abfahrt"};
    static final int[] TILES={17,11,7,9,35,34,11,7,11,11,11,7};
    static final int[][] DIRECTIONS={{1,0},{0,1},{-1,0},{0,-1}};
    static final int[] LEVELS={0,1,-1};
    static final float EYE=2.30f;
    static final class Node {
        final int x,y,z,kind,choice;
        Node a,b;
        Railway.Train train;
        Node with(Railway.Train value){
            if(kind!=STATION)throw new IllegalArgumentException("Nur am Bahnhof");
            Node n=new Node(x,y,z,kind,choice);n.train=value;return n;
        }
        int degree;
        float ax,az,ay,bx,bz,by;
        Node(int x,int y,int z,int kind,int choice){
            this.x=x;this.y=y;this.z=z;this.kind=kind;this.choice=choice;
            if(kind<0||kind>=NAMES.length||choice<0||choice>5||(kind>=LOOP8?choice>3:kind!=SWITCH&&choice!=0))
                throw new IllegalArgumentException("Unbekannte Schiene");
        }
        // Journal version 8, reserved bytes keep this record within the shared wire contract.
        String encode(){
            byte[] data=new byte[15];data[0]=8;data[1]=(byte)kind;data[2]=(byte)choice;
            if(train!=null)java.nio.ByteBuffer.wrap(data,3,12).putLong(train.epoch)
                .put((byte)(train.coaches*8+train.vans)).put((byte)train.block).putShort((short)train.amount);
            return "mech_"+Base64.getUrlEncoder().withoutPadding().encodeToString(data);
        }
        int pairs(){return Math.max(1,degree*(degree-1)/2);}
        Node toggle(){return new Node(x,y,z,SWITCH,(choice+1)%pairs());}
        String direction(Node n){return n==null?"Ende":offsetX(n)>0?"+X":offsetX(n)<0?"−X":offsetZ(n)>0?"+Z":"−Z";}
        boolean special(){return kind>=LOOP8;}
        int fx(){return DIRECTIONS[choice][0];}
        int fz(){return DIRECTIONS[choice][1];}
        // The exit has a virtual support. Only the entrance is persisted.
        int outX(){return x+(kind==DROP?6*fx():-3*fz());}
        int outY(){return kind==DROP?y-8:y;}
        int outZ(){return z+(kind==DROP?6*fz():3*fx());}
        int radius(){return 4+2*(kind-LOOP8);}
        void link(Node[] around,int count){
            degree=count;a=count>0?around[0]:null;b=count>1?around[1]:null;
            if(count>2){
                int pick=choice%pairs();
                outer:for(int i=0;i<count;i++)for(int j=i+1;j<count;j++){
                    Node l=around[i],r=around[j];
                    if(kind==SWITCH?pick--==0:offsetX(l)+offsetX(r)==0&&offsetZ(l)+offsetZ(r)==0){
                        a=l;b=r;break outer;
                    }
                }
            }
            ax=a==null?-.5f:(a.x-x)*.5f;az=a==null?0:(a.z-z)*.5f;
            bx=b==null?-ax:(b.x-x)*.5f;bz=b==null?-az:(b.z-z)*.5f;
            ay=a==null?0:Math.max(0,a.y-y);by=b==null?0:Math.max(0,b.y-y);
            if(a!=null&&a.special()){ax=portX(a)*.5f;az=portZ(a)*.5f;ay=0;}
            if(b!=null&&b.special()){bx=portX(b)*.5f;bz=portZ(b)*.5f;by=0;}
            if(b==null){bx=-ax;bz=-az;}
        }
        int offsetX(Node n){return n.special()?portX(n):n.x-x;}
        int offsetZ(Node n){return n.special()?portZ(n):n.z-z;}
        boolean loopAhead(int direction){
            Node prev=this,next=direction>0?b:a;
            for(int i=0;i<16&&next!=null;i++){
                if(next.special())return next.kind!=DROP;
                if(next.kind!=POWER&&next.kind!=RAIL)return false;
                Node onward=next.a==prev?next.b:next.b==prev?next.a:null;
                prev=next;next=onward;
            }
            return false;
        }
        int portX(Node n){return n.x-n.fx()==x&&n.z-n.fz()==z?n.fx():-n.fx();}
        int portZ(Node n){return n.x-n.fx()==x&&n.z-n.fz()==z?n.fz():-n.fz();}
        // Two radius-three quarter circles with a two-block vertical straight.
        static final double ARC=1.5*Math.PI,SPAN=2*ARC+3;
        double angle(float t){
            if(kind!=DROP)return t*2*Math.PI;
            double s=t*SPAN-1;
            return -Math.min(ARC,Math.min(Math.max(0,s),SPAN-1-s))/3;
        }
        float along(float t){
            if(kind!=DROP)return (float)(radius()*Math.sin(angle(t)))+t*t*(3-2*t)-.5f;
            double s=t*SPAN-1;
            if(s<0)return (float)s+.5f;
            return (float)(s<ARC?3*Math.sin(s/3):s>ARC+2?6-3*Math.sin((SPAN-1-s)/3):3)+.5f;
        }
        float rise(float t){
            if(kind!=DROP)return (float)(radius()*(1-Math.cos(angle(t))));
            double s=t*SPAN-1;
            if(s<0)return 0;
            return (float)(s<ARC?3*Math.cos(s/3)-3:s>ARC+2?-5-3*Math.cos((SPAN-1-s)/3):ARC-s-3);
        }
        float lateral(float t){return kind==DROP?0:3*t*t*(3-2*t);}
        float forwardRate(float t){
            return (float)(kind==DROP?SPAN*Math.cos(angle(t)):2*Math.PI*radius()*Math.cos(angle(t))+6*t*(1-t));
        }
        float sideRate(float t){return kind==DROP?0:18*t*(1-t);}
        float bank(float t){
            return kind==BANK?(float)(Math.sin(Math.PI*t)*1.0*(az*bx-ax*bz)*4):0;
        }
        float x(float t){if(special())return x+.5f+fx()*along(t)-fz()*lateral(t);return x+.5f+(1-t)*(1-t)*ax+t*t*bx;}
        float y(float t){if(special())return y+1.14f+rise(t);return y+1.14f+(1-t)*ay+t*by;}
        float z(float t){if(special())return z+.5f+fz()*along(t)+fx()*lateral(t);return z+.5f+(1-t)*(1-t)*az+t*t*bz;}
        float dx(float t){if(special())return fx()*forwardRate(t)-fz()*sideRate(t);return 2*((t-1)*ax+t*bx);}
        float dy(float t){if(special())return (float)((kind==DROP?SPAN:2*Math.PI*radius())*Math.sin(angle(t)));return by-ay;}
        float dz(float t){if(special())return fz()*forwardRate(t)+fx()*sideRate(t);return 2*((t-1)*az+t*bz);}
        float length(float t){float u=dx(t),v=dy(t),w=dz(t);return (float)Math.sqrt(u*u+v*v+w*w);}
        float yaw(float t,int sign){return (float)Math.atan2(-dx(t)*sign,-dz(t)*sign);}
    }
    // Orthonormal frame shared by the rails, car, eye and free-look camera.
    static final class Frame {
        float x,y,z,fx,fy,fz,ux,uy,uz,rx,ry,rz;
        void at(Node n,float t,int sign){
            x=n.x(t);y=n.y(t);z=n.z(t);
            fx=n.dx(t);fy=n.dy(t);fz=n.dz(t);
            float len=(float)Math.sqrt(fx*fx+fy*fy+fz*fz);
            fx*=sign/len;fy*=sign/len;fz*=sign/len;
            if(n.special()){
                float along=fx*n.fx()+fz*n.fz(),d=(float)Math.hypot(along,fy);
                ux=-n.fx()*fy*sign/d;uy=along*sign/d;uz=-n.fz()*fy*sign/d;
            }else{
                float d=(float)Math.hypot(fx,fz),roll=n.bank(t)*sign;
                float c=(float)Math.cos(roll),s=(float)Math.sin(roll);
                ux=(-fx*fy*c-fz*s)/d;uy=d*c;uz=(-fz*fy*c+fx*s)/d;
            }
            rx=fy*uz-fz*uy;ry=fz*ux-fx*uz;rz=fx*uy-fy*ux;
        }
        void view(float pan,float tilt,float[] v){
            float c=(float)Math.cos(pan),s=(float)Math.sin(pan);
            float a=(float)Math.cos(tilt),b=(float)Math.sin(tilt);
            float i=fx*c-rx*s,j=fy*c-ry*s,k=fz*c-rz*s;
            v[0]=i*a+ux*b;v[1]=j*a+uy*b;v[2]=k*a+uz*b;
            v[3]=ux*a-i*b;v[4]=uy*a-j*b;v[5]=uz*a-k*b;
        }
    }
    final Map<Integer,Node> nodes=new LinkedHashMap<>();
    final List<Node> stations=new ArrayList<>();
    boolean dirty;
    final Railway railway=new Railway();
    final Ride ride=new Ride();
    static boolean tag(String value){return value.startsWith("mech_CA");}
    Node get(World w,int x,int y,int z){return nodes.isEmpty()||!w.contains(x,y,z)?null:nodes.get(w.idx(x,y,z));}
    void set(World w,Node n){
        nodes.put(w.idx(n.x,n.y,n.z),n);dirty=true;
    }
    void remove(World w,int x,int y,int z){
        if(!nodes.isEmpty()&&nodes.remove(w.idx(x,y,z))!=null)dirty=true;
    }
    void update(World w,int x,int y,int z,String value)throws IOException{
        if(!tag(value)){remove(w,x,y,z);return;}
        try{
            byte[] data=Base64.getUrlDecoder().decode(value.substring(5));
            if(data.length!=15||!w.contains(x,y,z)||y==0)throw new IOException("Schienenposition ungültig");
            Node n=new Node(x,y,z,data[1],data[2]);
            java.nio.ByteBuffer payload=java.nio.ByteBuffer.wrap(data,3,12);
            long time=payload.getLong();
            if(time!=0){
                int cars=payload.get()&255;
                n=n.with(new Railway.Train(time,cars/8,cars%8,payload.get()&255,payload.getShort()));
            }
            if(!value.equals(n.encode()))throw new IOException("Schienendaten ungültig");
            Node old=get(w,x,y,z);
            if(old==null||!value.equals(old.encode()))set(w,n);
        }catch(IllegalArgumentException ex){throw new IOException("Schiene ungültig",ex);}
    }
    void link(World w){
        if(!dirty)return;
        stations.clear();
        Node[] around=new Node[4];
        Map<Integer,Node> exits=new HashMap<>();
        for(Node n:nodes.values())if(n.special()&&w.contains(n.outX(),n.outY(),n.outZ()))
            exits.put(w.idx(n.outX(),n.outY(),n.outZ()),n);
        for(Node n:nodes.values()){
            if(n.special()){
                n.a=get(w,n.x-n.fx(),n.y,n.z-n.fz());
                n.b=get(w,n.outX()+n.fx(),n.outY(),n.outZ()+n.fz());
                if(n.a!=null&&n.a.special())n.a=null;
                if(n.b!=null&&n.b.special())n.b=null;
                n.degree=(n.a==null?0:1)+(n.b==null?0:1);
                continue;
            }
            int count=0;
            for(int[] d:DIRECTIONS)for(int dy:LEVELS){
                int x=n.x+d[0],z=n.z+d[1];
                Node adjacent=get(w,x,n.y+dy,z);
                if(adjacent!=null&&adjacent.special()&&(dy!=0||d[0]!=adjacent.fx()||d[1]!=adjacent.fz()))continue;
                if(adjacent==null&&dy==0&&!exits.isEmpty()&&w.contains(x,n.y,z)){
                    Node out=exits.get(w.idx(x,n.y,z));
                    if(out!=null&&d[0]==-out.fx()&&d[1]==-out.fz())adjacent=out;
                }
                if(adjacent!=null){around[count++]=adjacent;break;}
            }
            n.link(around,count);
            if(n.kind==STATION&&count>0)stations.add(n);
        }
        dirty=false;
        railway.rebuild(w);
    }
    void validate(World w,int x,int y,int z){
        // A journal removal can arrive before the next animation frame.
        w.machines.rebuild(w);
        if(!w.solid(x,y,z)||y==0||w.get(x,y,z)==6)throw new IllegalArgumentException("Festen Unterbau anvisieren");
        if(w.home.reserved(w,x,y,z)||w.machines.occupied(w,x,y,z)||w.mechanics.at(w,x,y,z)!=null||
            w.art.marks.containsKey(w.idx(x,y,z))||w.art.reserved(x,y,z))
            throw new IllegalArgumentException("Dieser Block ist bereits belegt");
        for(int h=1;h<=3;h++)if(w.solid(x,y+h,z)||w.machines.occupied(w,x,y+h,z))
            throw new IllegalArgumentException("Drei Blöcke über der Strecke freilassen");
    }
    static boolean clear(World w,Frame frame){return clear(w,frame,null);}
    static boolean clear(World w,Frame frame,int[] obstacle){
        for(int i=0;i<=6;i++){
            float h=i*.42f;
            float x=frame.x+h*frame.ux,y=frame.y+h*frame.uy,z=frame.z+h*frame.uz;
            if(x<.32f||x>w.width-.32f||z<.32f||z>w.depth-.32f||y<1||y>World.H-.2f)return false;
            for(int a=(int)(x-.3f);a<=(int)(x+.3f);a++)
                for(int b=(int)(y-.11f);b<=(int)(y+.16f);b++)
                    for(int c=(int)(z-.3f);c<=(int)(z+.3f);c++)
                        if(w.solid(a,b,c)||w.machines.occupied(w,a,b,c)||w.home.reserved(w,a,b,c)){
                            if(obstacle!=null){obstacle[0]=a;obstacle[1]=b;obstacle[2]=c;}
                            return false;
                        }
        }
        return true;
    }
    void validatePiece(World w,Node n){
        validate(w,n.x,n.y,n.z);
        for(Node other:nodes.values())if(other.special()&&(other.x!=n.x||other.y!=n.y||other.z!=n.z)){
            if(other.outX()==n.x&&other.outY()==n.y&&other.outZ()==n.z||
                n.special()&&other.outX()==n.outX()&&other.outY()==n.outY()&&other.outZ()==n.outZ())
                throw new IllegalArgumentException("Ausfahrt freilassen");
        }
        if(!n.special())return;
        for(Node other:nodes.values()){
            if(!other.special()||other.x==n.x&&other.y==n.y&&other.z==n.z||
                Math.abs(other.x-n.x)>22||Math.abs(other.z-n.z)>22||Math.abs(other.y-n.y)>26)continue;
            for(int i=0;i<=96;i++){
                float t=i/96f,x=n.x(t),y=n.y(t),z=n.z(t);
                for(int j=0;j<=96;j++){
                    float u=j/96f,dy=y-other.y(u);
                    if(Math.abs(dy)>1)continue;
                    float dx=x-other.x(u),dz=z-other.z(u);
                    if(dx*dx+dy*dy+dz*dz<1)throw new IllegalArgumentException("Hier kreuzen sich zwei Bahnen");
                }
            }
        }
        if(!w.contains(n.outX()+n.fx(),n.outY(),n.outZ()+n.fz())||n.outY()<1||
           !w.contains(n.x-n.fx(),n.y,n.z-n.fz()))throw new IllegalArgumentException("Mehr Platz bis zum Weltrand nötig");
        if(get(w,n.outX(),n.outY(),n.outZ())!=null)throw new IllegalArgumentException("Entferne das Gleis an der Ausfahrt");
        Frame p=new Frame();
        int[] obstacle={-1,0,0};
        int steps=n.kind==DROP?64:32*n.radius();
        for(int i=0;i<=steps;i++){
            p.at(n,(float)i/steps,1);
            if(!clear(w,p,obstacle))throw new IllegalArgumentException(obstacle[0]<0?"Strecke außerhalb der Welt":
                "Blockiert bei X "+obstacle[0]+" Y "+obstacle[1]+" Z "+obstacle[2]);
        }
    }
    boolean hasTrain(World w,int x,int y,int z){Node n=get(w,x,y,z);return n!=null&&n.train!=null;}
    boolean trains(){for(Node n:nodes.values())if(n.train!=null)return true;return false;}
    void writeTrains(DataOutputStream out,World w)throws IOException{
        int count=0;for(Node n:nodes.values())if(n.train!=null)count++;
        out.writeInt(count);
        for(Node n:nodes.values())if(n.train!=null){out.writeInt(w.idx(n.x,n.y,n.z));out.writeUTF(n.encode());}
    }
    void readTrains(DataInputStream in,World w)throws IOException{
        int count=in.readInt();if(count<0||count>nodes.size())throw new IOException("Zuganzahl");
        while(count-->0){
            int id=in.readInt();Node n=nodes.get(id);
            if(n==null||n.kind!=STATION||n.train!=null)throw new IOException("Bahnhof");
            update(w,n.x,n.y,n.z,in.readUTF());
            if(nodes.get(id)==null||nodes.get(id).train==null)throw new IOException("Zug fehlt");
        }
        link(w);
    }
    void write(DataOutputStream out,World w)throws IOException{
        out.writeInt(nodes.size());
        for(Node n:nodes.values()){out.writeInt(w.idx(n.x,n.y,n.z));out.writeByte(n.kind);out.writeByte(n.choice);}
    }
    void read(DataInputStream in,World w)throws IOException{
        int size=in.readInt();if(size<0||size>w.blocks.length)throw new IOException("Schienenanzahl ungültig");
        for(int i=0;i<size;i++){
            int k=in.readInt();if(k<0||k>=w.blocks.length||nodes.containsKey(k))throw new IOException("Schienenposition ungültig");
            int x=k%w.width,y=k/w.width/w.depth,z=k/w.width%w.depth;
            if(!w.solid(x,y,z)||y==0)throw new IOException("Unterbau fehlt");
            try{set(w,new Node(x,y,z,in.readUnsignedByte(),in.readUnsignedByte()));}
            catch(IllegalArgumentException e){throw new IOException("Schienendaten ungültig",e);}
        }
        link(w);
    }
    Node nearby(World w){
        link(w);
        Node nearest=null;
        float best=Float.POSITIVE_INFINITY;
        for(Node n:stations){
            float x=n.x(.5f),y=n.y(.5f),z=n.z(.5f);
            float dx=x-w.x,dz=z-w.z,dy=y+1.6f-w.y;
            float horizontal=dx*dx+dz*dz,score=horizontal+dy*dy;
            if(horizontal>12.25f||Math.abs(dy)>1.65f||score>=best)continue;
            if(w.collides(x,y+EYE,z)||!w.clearLine(w.x,w.y,w.z,x,y+1,z))continue;
            nearest=n;best=score;
        }
        return nearest;
    }
    final class Ride {
        float heading,incline,pan,tilt;
        final Frame frame=new Frame();
        final float[] view=new float[6];
        boolean oriented(){return active()&&!airborne&&train<0&&(node.special()||node.kind==BANK);}
        void look(World w,float dx,float dy){
            pan=(float)Math.IEEEremainder(pan+dx,2*Math.PI);
            float base=oriented()?0:incline;
            tilt=Math.max(-1.48f-base,Math.min(1.48f-base,tilt+dy));
            camera(w);
        }
        void camera(World w){
            if(oriented()){
                frame.view(pan,tilt-.14f,view);
                w.yaw=(float)Math.atan2(-view[0],-view[2]);
                w.pitch=(float)Math.asin(Math.max(-1,Math.min(1,view[1])));
                return;
            }
            w.yaw=(float)Math.IEEEremainder(heading+pan,2*Math.PI);
            w.pitch=Math.max(-1.48f,Math.min(1.48f,incline+tilt));
        }
        volatile Node node;
        float t,speed,vx,vy,vz;
        int sign,entrySign,train=-1,car;
        long trainEpoch;
        boolean airborne,departing;
        String notice="";
        boolean active(){return node!=null;}
        void stop(String reason){train=-1;node=null;airborne=false;notice=reason;speed=0;}
        void start(World w,Node station,int direction){
            link(w);
            if(station==null||station.kind!=STATION||get(w,station.x,station.y,station.z)!=station||
                (direction>0?station.b:station.a)==null)throw new IllegalArgumentException("Station mit der Strecke verbinden");
            if(w.collides(station.x(.5f),station.y(.5f)+EYE,station.z(.5f)))throw new IllegalArgumentException("Station blockiert");
            train=-1;heading=incline=pan=tilt=0;
            node=station;t=.5f;sign=direction;speed=5.5f;airborne=false;departing=true;notice="";
            place(w,1);
        }
        void place(World w,float blend){
            if(oriented()){
                int facing=node.special()?entrySign:sign;
                frame.at(node,t,facing);
                float eye=node.special()?EYE:.38f;
                float px=frame.x+frame.ux*eye,py=frame.y+EYE+(frame.uy-1)*eye,pz=frame.z+frame.uz*eye;
                if((node.special()&&!clear(w,frame))||w.collides(px,py,pz)){stop("Strecke blockiert");return;}
                w.x=px;w.y=py;w.z=pz;heading=node.yaw(t,facing);incline=-.14f;
                camera(w);return;
            }
            float x=node.x(t),y=node.y(t)+EYE,z=node.z(t);
            if(w.collides(x,y,z)){stop("Strecke blockiert");return;}
            w.x=x;w.y=y;w.z=z;
            float yaw=node.yaw(t,sign);
            heading=(float)Math.IEEEremainder(heading+Math.IEEEremainder(yaw-heading,2*Math.PI)*blend,2*Math.PI);
            float pitch=(float)Math.atan2(node.dy(t)*sign,Math.hypot(node.dx(t),node.dz(t)))*.68f-.14f;
            incline+=(pitch-incline)*blend;camera(w);
        }
        void tick(World w,float dt){
            link(w);
            int steps=Math.max(1,(int)Math.ceil(dt/.005f));
            for(int i=0;i<steps&&active();i++){
                float h=dt/steps;
                if(airborne){flight(w,h);continue;}
                if(get(w,node.x,node.y,node.z)!=node){stop("Strecke verändert");break;}
                float length=node.length(t);
                float acceleration=-16*sign*node.dy(t)/length-.22f;
                if(node.kind==POWER&&(speed<15||speed<25&&node.loopAhead(sign)))acceleration+=42;
                if(node.kind==LIFT){
                    acceleration=0;
                    speed+=Math.max(-24*h,Math.min(24*h,3-speed));
                }
                if(node.kind==BRAKE&&speed>3)acceleration-=Math.min(70,(speed-3)/h);
                speed=Math.min(26,speed+acceleration*h);
                if(speed<=0){
                    if(acceleration< -1){sign=-sign;speed=.15f;departing=false;}
                    else{stop("Kein Schwung · Antrieb ergänzen");break;}
                }
                float before=t;
                t+=sign*speed*h/length;
                boolean middle=sign>0?before<.5f&&t>=.5f:before>.5f&&t<=.5f;
                Node next=sign>0?node.b:node.a;
                if(middle&&!departing){
                    if(node.kind==JUMP){
                        t=.5f;place(w,1);if(!active())break;
                        airborne=true;vx=-(float)Math.sin(heading)*speed;vz=-(float)Math.cos(heading)*speed;vy=6.5f;
                        continue;
                    }
                    if(node.kind==STATION||next==null&&!node.special()){
                        t=.5f;place(w,1);if(active())stop(node.kind==STATION?"Station erreicht":"Streckenende");break;
                    }
                }
                if(t<0||t>1){
                    if(next==null||next.a!=node&&next.b!=node){stop("Streckenende · Anschluss prüfen");break;}
                    if(next.special()&&(next.a==null||next.b==null)){
                        stop("Gerade Schienen an Ein- und Ausfahrt ergänzen");break;
                    }
                    float left=Math.max(-t,t-1)*length;
                    sign=next.a==node?1:-1;entrySign=sign;node=next;departing=false;
                    t=sign>0?left/node.length(0):1-left/node.length(1);
                }
                place(w,Math.min(1,h*18));
            }
        }
        void flight(World w,float h){
            vy-=20*h;
            float x=w.x+vx*h,y=w.y+vy*h,z=w.z+vz*h;
            if(vy<0){
                int bx=(int)x,by=(int)Math.floor(y-EYE-1),bz=(int)z;
                for(int d=-1;d<=1;d++){
                    Node rail=get(w,bx,by+d,bz);
                    if(rail==null||rail==node||rail.special()||rail.degree==0)continue;
                    float best=1,at=0;
                    for(int j=0;j<=12;j++){
                        float f=j/12f,dx=x-rail.x(f),dz=z-rail.z(f),dist=dx*dx+dz*dz;
                        if(dist<best){best=dist;at=f;}
                    }
                    float gap=y-EYE-rail.y(at);
                    if(best>.12f||gap>.12f||gap<-.2f)continue;
                    node=rail;t=at;sign=vx*rail.dx(t)+vz*rail.dz(t)>=0?1:-1;airborne=false;
                    place(w,1);
                    if(active()&&node.kind==STATION)stop("Station erreicht");
                    return;
                }
            }
            if(w.collides(x,y,z)){stop("Landung · Fahrt beendet");return;}
            w.x=x;w.y=y;w.z=z;incline=(float)Math.atan2(vy,speed)*.6f-.14f;camera(w);
        }
    }
}
