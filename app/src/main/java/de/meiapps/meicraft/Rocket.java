package de.meiapps.meicraft;

import static de.meiapps.meicraft.Ships.*;

/** Vertical test flight. Only the touchdown time travels over the network. */
final class Rocket {
    static final int COUNTDOWN=5000, LEG=4500, COAST=3000, DURATION=COUNTDOWN+2*LEG+COAST;
    // Camera cues use the same touchdown clock as the deck, including late joiners.
    static final int IGNITION=DURATION-COUNTDOWN, SPACE=IGNITION-1200, APPROACH=1500;
    static boolean outside(long left,boolean travel){
        return left<=SPACE&&left>(travel?0:APPROACH);
    }
    static float journey(long left,boolean travel){
        float t=travel?(SPACE-left)/(float)(SPACE-LEG)
                :Math.min(SPACE-left,left-APPROACH)/(float)(SPACE-LEG-COAST);
        t=Math.max(0,Math.min(1,t));
        return t*t*(3-2*t);
    }
    final int rise,engine;
    Rocket(World w,Hull h){
        int low=h.bottom(),top=low,feet=0,nozzle=-1;
        require(h.parts.size()<=128,"Testflug mit höchstens 128 Blöcken");
        for(int p:h.parts){
            int block=w.get(x(p),y(p),z(p));
            top=Math.max(top,y(p));
            if(y(p)==low){
                require(block==Materials.COAL,"Unten nur Kohleblöcke als Landefüße");
                feet++;
            }
            if(block==Materials.EMBER&&y(p)==low+1)nozzle=p;
        }
        require(feet>=2&&y(h.helm)==low+1,"Mindestens zwei Füße und den Steuerblock direkt darüber bauen");
        require(nozzle!=-1,"Glutstein auf Höhe des Steuerblocks einbauen");
        boolean tip=false;
        for(int p:h.parts)if(y(p)==top&&w.get(x(p),top,z(p))==14)tip=true;
        require(tip&&top>=y(h.helm)+3,"Eisen an der Spitze mindestens drei Blöcke über dem Steuerblock");
        rise=Math.min(14,World.H-top-3);
        require(rise>=4,"Startplatz zu hoch, baue weiter unten");
        engine=nozzle;
    }
    void checkPad(World w,Hull h){
        require(h.lift==0&&h.landed(w),"Alle Füße brauchen ebenen Boden");
        for(int p:h.parts){
            int a=x(p),c=z(p);
            for(int j=y(p)+1;j<=y(p)+rise+2;j++){
                if(h.parts.contains(key(a,j,c)))continue;
                require(w.get(a,j,c)==0&&!w.machines.reserved.get(w.idx(a,j,c))&&!w.home.reserved(w,a,j,c),
                    "Flugbahn freiräumen bei "+a+" / "+j+" / "+c);
                for(Hull other:w.ships.all.values())if(other.helm!=h.helm)
                    require(!other.rotorCell(a,j,c)&&!other.at(a+.5f,j-Math.round(other.offset(a+.5f,c+.5f)),c+.5f)
                        &&!other.inRocketPath(a,j,c),"Fahrzeug in der Flugbahn");
            }
        }
        require(h.fits(w),h.blockedMessage());
    }
    Hull launch(World w,Hull h,long now,boolean suited){
        require(suited,"Zuerst Raumanzug anziehen");
        require(h.until<=now&&h.lift==0,"Testflug läuft bereits");
        require(h.deck(w.x,w.y,w.z)&&h.nearHelm(w),"Stell dich auf das Startdeck");
        require(!w.story||w.progress.inventory[Materials.COAL]>0,"Ein Kohleblock als Treibstoff fehlt");
        checkPad(w,h);
        Hull next=h.copy();next.bow=Float.NaN;next.until=now+DURATION;
        return next;
    }
    static void fuel(Story inventory,Hull old,Hull next){
        if(old==null||next==null||next.rocket==null||old.until==next.until)return;
        require(inventory.inventory[Materials.COAL]>0,"Ein Kohleblock als Treibstoff fehlt");
        inventory.inventory[Materials.COAL]--;
    }
    float height(long remaining){
        if(remaining<=0||remaining>=DURATION-COUNTDOWN)return 0;
        float t=Math.min(1,Math.min(remaining,DURATION-COUNTDOWN-remaining)/(float)LEG);
        return rise*t*t*(3-2*t);
    }
    String status(long remaining){
        if(remaining>DURATION-COUNTDOWN)return "Start in "+((remaining-DURATION+COUNTDOWN+999)/1000)+" s";
        String phase=remaining>LEG+COAST?"Aufstieg":remaining>LEG?"Aussicht":"Rückkehr";
        return phase+" · "+Math.round(height(remaining))+" Blöcke";
    }
}
