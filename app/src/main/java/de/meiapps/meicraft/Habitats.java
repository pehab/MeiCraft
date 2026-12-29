package de.meiapps.meicraft;

/** Small, deterministic encounters. Only inspect the nearby columns on habitat refresh. */
final class Habitats {
    static final int FISH=5,BIRD=6,FROG=7,TURTLE=8,FIREFLY=9,RAIN_FROG=10,UNICORN=11,CAMEL=12,FOX=13,CHAMELEON=14;
    static final String[] NAMES={"Fisch","Vogel","Frosch","Schildkröte","Glühwürmchen","Regenfrosch","Einhorn","Kamel","Schneefuchs","Chamäleon"};
    static final String[] HINTS={
        "Schau unter die Wasseroberfläche.","Schau über Bäume und hohe Gipfel.",
        "Suche einen feuchten Platz am Ufer.","Suche auf dem Sand am Wasser.",
        "Nachts funkelt es über den Wiesen.","Bei kräftigem Regen glänzt ein blauer Frosch am Ufer.",
        "Manchmal wartet am Fuß des Regenbogens ein besonderer Gast. Schau unter Ziele nach.",
        "Nur in der Wüstenwelt auf trockenen Dünen.","Suche auf dem Schnee hoher Gipfel.",
        "Schau an den Baumstämmen in den Oasen der Wüstenwelt nach."};
    static final String[] GREETINGS={
        "Blubb! Der Fisch schlägt mit der Flosse.","Der Vogel flattert auf.","Quak! Ein kleiner Sprung.",
        "Die Schildkröte nickt dir zu.","Ein kleiner Lichtgruß!","Der Regenfrosch tanzt im Regen.",
        "Das Einhorn schenkt dir einen Sternenglanz!",
        "Das Kamel begrüßt dich mit einem Brummen.","Der Schneefuchs wedelt mit seiner weißen Rute.",
        "Das Chamäleon rollt seinen Schwanz ein und wechselt die Farbe!"};
    static int entry(int kind){return kind<FISH?kind:Discovery.EXTRA+kind-FISH;}
    static boolean wet(World w,int x,int y,int z){
        for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++){
            if(w.get(x+i,y,z+j)==10||w.get(x+i,y-1,z+j)==10||w.get(x+i,y-2,z+j)==10)return true;
        }
        return false;
    }
    static int species(World w,int x,int y,int z,long h,boolean dark){
        int ground=w.get(x,y,z);
        if(ground==10&&w.get(x,y-1,z)==10)return FISH;
        if(ground==1||ground==4||ground==2){
            if(wet(w,x,y,z)){
                if(w.weather.rain>.7f&&(h&3)==0)return RAIN_FROG;
                if(ground==4&&(h&1)==0)return TURTLE;
                return FROG;
            }
            if(ground==4&&w.terrainVersion==4&&(h&3)==0)return CAMEL;
            if(ground==1&&dark)return FIREFLY;
        }
        if(ground==12&&(h&3)==0)return FOX;
        if(!dark&&(ground==6||ground==12||ground==3&&y>=24||ground==1&&(h&7)==0))return BIRD;
        return -1;
    }
    static void find(World w,Wildlife wildlife,int i,int j,boolean dark){
        long seed=Materials.hash(w.seed,i,109,j);
        if((seed&3)==0)return;
        for(int k=0;k<8;k++){
            long h=Materials.hash(seed,k,4,7);
            int x=i*12+1+(int)((h>>>1)%9),z=j*12+1+(int)((h>>>12)%9);
            int y=World.H-1;
            while(y>0&&w.get(x,y,z)==0)y--;
            if(y==0||y>=World.H-3||w.machines.hidden.get(w.idx(x,y,z)))continue;
            int kind=species(w,x,y,z,h,dark);
            if(kind<0||kind==CAMEL&&k>1)continue;
            int len=0;
            while(len<3&&w.contains(x+len+1,y,z)&&w.get(x+len+1,y,z)==w.get(x,y,z)
                    &&w.get(x+len+1,y+1,z)==0&&w.get(x+len+1,y+2,z)==0)len++;
            if(kind==FISH&&len<1)continue;
            if(kind==BIRD&&len<2)continue;
            wildlife.nearby.add(new Wildlife.Animal(kind,x,y,z,1,0,len,(int)(h&65535)));
            return;
        }
    }
    // One world-space endpoint, independent of observer position or active sector.
    static Wildlife.Animal endpoint(World w){
        for(int i=0;i<256;i++){
            int x=40+i%16,z=40+i/16;
            int y=World.H-1;
            while(y>0&&w.get(x,y,z)==0)y--;
            int block=w.get(x,y,z);
            if(y>0&&y<World.H-3&&block!=10&&block!=15&&block!=6&&!w.machines.hidden.get(w.idx(x,y,z)))
                return new Wildlife.Animal(UNICORN,x,y,z,0,0,0,0);
        }
        return null;
    }
    static void pose(Wildlife.Animal a,long now){
        double phase=(Math.floorMod(now,12000L)+a.offset)*.00418879;
        a.stride=(float)Math.sin(phase*2);
        switch(a.kind){
            case FISH:a.py-=.86f+.09f*a.stride;break;
            case BIRD:a.py+=1.25f+.2f*(float)Math.sin(phase);break;
            case FIREFLY:a.py+=.78f+.36f*(float)Math.sin(phase);a.pz+=.28f*a.stride;break;
            case FROG:case RAIN_FROG:a.py+=.37f*Math.max(0,a.stride);break;
            case UNICORN:if(a.pet==null)a.yaw=.6f*(float)Math.sin(phase*.25);break;
            default:break;
        }
    }
}
