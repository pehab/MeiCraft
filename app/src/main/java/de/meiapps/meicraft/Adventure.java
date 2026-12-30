package de.meiapps.meicraft;

/** Seeded landmarks are built only on pristine terrain. No edits to existing worlds on load. */
final class Adventure {
    static final String[] NAMES={"Kristallhöhle","Verlassene Mine","Schiffswrack","Wüstentempel","Baumhaus","Inselruine"};
    static final String[] PRIZES={"Amethyst","Drachenschädel","Aquamarin","Skarabäus","Bernstein","Spiralfossil"};
    static final String[] CLUES={"Folge den Stufen zum unterirdischen See.","Such unter den Holzbalken nach dem Licht.",
        "Tauche zum Deck zwischen den Planken.","Steige auf die Sandstufen beim Tor.",
        "Folge der Holztreppe in die Baumkrone.","Schau zwischen die zerbrochenen Säulen."};
    static final int[] COLORS={0xab72ed,0xffebb2,0x24d4dd,0xeeb438,0xf48529,0xf5c4a0};
    static final int[][] LOCAL={{16,17},{47,17},{78,17},{17,77},{46,77},{78,77}};
    static final int[][] SHARED={{24,25},{69,68},{139,35},{35,140},{119,124},{166,165}};
    final Site[] sites=new Site[6];
    int active=-1,step,profile=-1;
    long nextScan;
    static final class Site {
        final int kind,x,z,pattern;
        int y=-1;
        float door;
        boolean solved;
        Site(int kind,int x,int z,long hash){
            this.kind=kind;this.x=x;this.z=z;
            pattern=(int)Math.floorMod(hash,6L);
        }
        int symbol(int i){return (pattern%3+(pattern<3?i:2*i))%3;}
        boolean valid(World w){
            return y>=1&&w.get(x,y,z)==11&&w.get(x,y,z-1)==Materials.POLISHED;
        }
        void locate(World w){
            if(valid(w))return;
            for(y=World.H-4;y>=1;y--)if(valid(w))return;
        }
        boolean standing(World w){
            return valid(w)&&Math.abs(w.x-x-.5)<.54&&Math.abs(w.z-z-.5)<.54&&Math.abs(w.y-y-2.6)<.36;
        }
    }
    Adventure(long seed,boolean online){
        int shift=(int)Math.floorMod(Materials.hash(seed,6,9,2),6L);
        for(int i=0;i<6;i++){
            int[] p=(online?SHARED:LOCAL)[(i+shift)%6];
            long hash=Materials.hash(seed,i,31,77);
            sites[i]=new Site(i,p[0]+(int)Math.floorMod(hash,7L)-3,p[1]+(int)Math.floorMod(hash>>12,7L)-3,hash>>20);
        }
    }
    void tick(World w,long now,float dt,int slot,int prizes){
        if(profile!=slot){active=-1;step=0;profile=slot;nextScan=0;}
        boolean scan=now>=nextScan||nextScan-now>500;
        if(scan)nextScan=now+350;
        int found=-1;
        for(Site s:sites){
            if(Math.abs(w.x-s.x)>32||Math.abs(w.z-s.z)>32)continue;
            if(scan)s.locate(w);
            s.solved=(prizes&(1<<s.kind))!=0;
            s.door=Math.max(0,Math.min(1,s.door+(s.solved?1:-1)*dt*2));
            if(s.standing(w))found=s.kind;
        }
        if(found!=active){active=found;step=0;}
    }
    boolean press(World w,int button){
        if(active<0||!sites[active].standing(w)||sites[active].solved)return false;
        Site s=sites[active];
        if(button!=s.symbol(step)){step=0;return false;}
        if(++step<3)return false;
        step=0;s.solved=true;return true;
    }
    boolean blocked(World w,float x,float y,float z){
        for(Site s:sites)if(s.y>0&&s.door<.85f&&Math.abs(x-s.x-.5)<.78&&Math.abs(z-s.z+1.5)<.36&&
            y>s.y+.85f&&y<s.y+4.6f&&s.valid(w))return true;
        return false;
    }
    void build(World w,int ox,int oz){
        for(Site s:sites){
            int x=s.x-ox,z=s.z-oz;
            if(x<8||z<8||x>=w.width-8||z>=w.depth-8)continue;
            new Build(w,x,z,s.kind).place();
        }
        w.forge.initialize(w);
    }
    static final class Build {
        final World w;
        final int cx,cz,k;
        int floor;
        Build(World w,int x,int z,int kind){this.w=w;cx=x;cz=z;k=kind;}
        void put(int x,int y,int z,int type){
            int level=floor+y;
            if(level<=1||level>=World.H)return;
            int id=w.idx(cx+x,level,cz+z);
            if(w.blocks[id]==type)return;
            if(!w.online)w.nature.changed(cx+x,level,cz+z);
            w.blocks[id]=(byte)type;
        }
        void box(int x,int y,int z,int right,int top,int back,int type){
            for(int i=x;i<=right;i++)for(int j=y;j<=top;j++)for(int t=z;t<=back;t++)put(i,j,t,type);
        }
        void place(){
            int surface=World.H-1;
            while(surface>2){
                int b=w.get(cx,surface,cz);
                if(b!=0&&b!=5&&b!=6&&b!=10&&b!=15)break;
                surface--;
            }
            surface=Math.max(13,Math.min(34,surface));
            floor=k<2?surface-5:k==2?9:k==4?surface+5:k==5?13:surface+1;
            int base=k<2?3:k==2||k==4?9:4;
            if(k==2||k==5){
                int sea=World.SEA-floor;
                for(int i=-7;i<=7;i++)for(int j=-7;j<=7;j++){
                    int r=i*i+j*j;
                    if(r>54)continue;
                    int bed=sea-5+(r>43?2:0);
                    box(i,2-floor,j,i,bed,j,4);
                    box(i,bed+1,j,i,sea,j,10);
                    box(i,sea+1,j,i,World.H-1-floor,j,0);
                    if(k==5&&r<=24)box(i,bed+1,j,i,0,j,4);
                }
            }else{
                box(-5,1,-5,5,World.H-1-floor,6,0);
                box(-5,2-floor,-5,5,k==4?-5:0,6,k==3?4:3);
            }
            if(k<2){
                // Sunken chamber with a covered roof and an open flight of stairs on the south side.
                box(-5,1,-5,5,5,-5,3);
                for(int d=-1;d<=1;d+=2)box(d*5,1,-4,d*5,5,4,3);
                box(-5,4,-5,5,5,3,3);
                box(-1,4,2,1,6,3,0);
                for(int i=1;i<=5;i++)box(-1,1,i+1,1,i,i+1,3);
                if(k==0){
                    box(-4,0,-3,-2,0,2,10);box(-4,-1,-3,-2,-1,2,19);
                    for(int i=0;i<5;i++)box(3,1,i-3,3,1+i%3,i-3,i%2==0?20:22);
                }else{
                    for(int j=-3;j<=3;j+=3){
                        for(int d=-1;d<=1;d+=2)box(d*3,1,j,d*3,3,j,5);
                        box(-3,3,j,3,3,j,9);
                    }
                    for(int j=-3;j<=3;j++){put(-2,0,j,17);put(2,0,j,13);}
                }
            }else if(k==2){
                for(int j=-4;j<=4;j++){
                    int r=Math.abs(j)>2?1:2;
                    box(-r,0,j,r,0,j,9);
                    put(r,1,j,5);if(j!=1&&j!=2)put(-r,1,j,5);
                }
                box(-1,1,-4,1,2,-4,9);box(1,1,1,1,5,1,5);
                box(-1,4,1,1,4,1,9);put(-1,3,1,12);
            }else if(k==3){
                for(int i=0;i<=4;i++)box(-5+i,i,-5+i,5-i,i,5-i,i==1?7:4);
                box(-2,1,-3,2,3,3,0);box(-1,1,4,1,3,5,0);
                for(int d=-1;d<=1;d+=2)box(d*2,1,2,d*2,3,2,23);
                put(0,3,0,11);
            }else if(k==4){
                box(-1,-5,-1,1,-1,1,5);box(-3,0,-3,3,0,3,9);
                for(int j=1;j<=5;j++)box(-1,-5,j+1,1,1-j,j+1,9);
                for(int i=-2;i<=2;i+=4)for(int j=-2;j<=2;j+=4){
                    box(i,1,j,i,4,j,5);box(i-1,4,j-1,i+1,5,j+1,6);
                }
                box(-2,4,-2,2,4,2,9);
            }else{
                for(int j=-2;j<=2;j+=4)for(int d=-1;d<=1;d+=2)box(d*3,1,j,d*3,d+j+4,j,7);
                box(-3,3,-2,0,3,-2,19);put(-2,1,0,23);
            }
            // A stepped bank on the south side makes the water accessible in rocky terrain.
            if(k==2||k==5){
                int sea=World.SEA-floor;
                for(int j=5;j<=7;j++){
                    int top=sea+j-6;
                    box(-1,sea-5,j,1,top,j,4);
                    box(-1,top+1,j,1,World.H-1-floor,j,0);
                    if(top<sea)box(-1,top+1,j,1,sea,j,10);
                }
            }
            // Shared clue tiles, pressure pad and lintel. The shutter is personal to the active book.
            box(-1,0,-3,1,0,1,base);
            put(0,0,0,11);put(0,0,-1,23);
            for(int d=-1;d<=1;d+=2)box(d,1,-2,d,2,-2,19);
            box(-1,3,-2,1,3,-2,7);
            put(0,1,-3,20);
        }
    }
}
