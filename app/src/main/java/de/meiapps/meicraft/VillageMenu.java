package de.meiapps.meicraft;

import static de.meiapps.meicraft.Village.*;

final class VillageMenu {
    final PlayMenu menu;
    final World w;
    final Village village;
    final GameView g;
    VillageMenu(PlayMenu menu){this.menu=menu;w=menu.world;g=menu.g;village=w.village;}
    void tell(String words){
        g.message(words);
        if(!menu.a.kids.automatic)menu.a.kids.say(words);
    }
    void open(){
        if(village==null){tell("Das Dorf findest du in einer neuen Welt.");return;}
        PlayMenu.Page page=menu.new Page("Dorf · Finde deine Nachbarn",true);
        for(int i=0;i<4;i++){
            int job=i;
            page.tile("person"+job,NAME[job]+" · "+JOB[job],"Zum Bewohner gehen oder in der Nähe sprechen",()->visit(job),0xff385a45);
        }
        page.tile("village","Zum Dorf","Zeigt den Weg zum Markt",()->{
            g.map.goal=g.map.new Point("Markt","⌂",0xffffca59,village.x+.5f,village.z+.5f);
            tell("Folge dem Pfeil. Öffne in der Nähe der Bewohner wieder das Dorf.");
        },0xff77532e);
        page.tile("room0","Einzug","Wie lade ich jemanden ein?",()->tell("Baue ein Haus mit Dach. Stelle ein Bett auf. Schau auf das Bett und wähle unter Wohnen Einziehen lassen."),0xff514970);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void visit(int job){
        synchronized(w){
            Person p=village.people[job];
            if(!village.near(w,job)){
                float x=p.visible?p.x:village.x+.5f,z=p.visible?p.z:village.z+.5f;
                WorldMap.Point goal=g.map.new Point(NAME[job],"♥",0xffffca59,x,z);
                goal.resident=job;g.map.goal=goal;
                if(!p.visible)tell("Geh zum Dorf. Prüfe, ob die Wege vor den Häusern frei sind.");
                else tell(NAME[job]+(p.home?" ist zu Hause.":" ist unterwegs.")+" Folge dem Pfeil und tippe in der Nähe noch einmal auf das Bild.");
                return;
            }
        }
        PlayMenu.Page page=menu.new Page(NAME[job]+" · "+JOB[job],true);
        page.tile("trade"+job,"Tauschen",words(job),()->offer(job),0xff276561);
        page.tile("trade"+(job+4),"Helfen",HELP[job]+" "+words(job+4),()->offer(job+4),0xff77532e);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    String words(int i){
        int[] d=DEAL[i];
        return "Gib mir "+d[1]+" "+World.NAMES[d[0]]+". Du bekommst "+d[3]+" "+World.NAMES[d[2]]+".";
    }
    void offer(int i){
        int[] d=DEAL[i];
        String description=(i>=4?HELP[i-4]+" ":"")+words(i);
        PlayMenu.Page page=menu.new Page(NAME[i%4]+" · "+(i>=4?"Helfen":"Tauschen"),true);
        page.tile("block"+d[0],"Geben · "+d[1]+" × "+World.NAMES[d[0]],description,()->offer(i),0xff77532e);
        page.tile("block"+d[2],"Bekommen · "+d[3]+" × "+World.NAMES[d[2]],description,()->offer(i),0xff245d57);
        page.tile("yes","Ja, tauschen",description,()->exchange(i),0xff32634d);
        page.tile("cancel","Nein, danke","Später wiederkommen",null,0xff843b43);
        page.show();menu.a.kids.say(description);
    }
    void exchange(int i){
        String result;
        synchronized(w){
            if(w!=g.world||!village.near(w,i%4)){tell("Komm wieder etwas näher.");return;}
            if(w.online){
                OnlineSession s=menu.a.online==null?null:menu.a.online.session;
                if(s==null||s.world!=w||!s.healthy||s.streaming){tell("Warte auf die Verbindung.");return;}
                s.progressAction(FIRST+i);return;
            }
            if(!w.story)result="Danke! Im Kreativmodus hast du schon alle Blöcke.";
            else{result=w.progress.craft(FIRST+i);w.revision++;}
        }
        menu.a.save();tell(result);
    }
}
