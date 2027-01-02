package de.meiapps.meicraft;

import static de.meiapps.meicraft.Adventure.*;

final class TreasureHunt {
    final GameView g;
    final World w;
    final PlayMenu menu;
    final MainActivity a;
    static final String[] KEYS={"Stern","Herz","Pfote"};
    static final String[] SYMBOLS={"star","heart","paw"};
    TreasureHunt(GameView game){g=game;w=g.world;menu=new PlayMenu(g);a=g.activity;}
    void open(){
        if(w!=g.world)return;
        if(w.adventure!=null&&w.adventure.active>=0){
            Site s=w.adventure.sites[w.adventure.active];
            if(!s.solved&&s.standing(w)){puzzle(s);return;}
        }
        chart();
    }
    void chart(){
        PlayMenu.Page page=menu.new Page("Schatzkarte · "+Integer.bitCount(g.book.treasures)+" / 6",true);
        if(w.adventure==null){
            page.tile("new","Neue Welt erforderlich","Die Bauwerke gibt es in neu erstellten Welten ab 2.10.",()->g.message("Bitte erstelle eine neue Welt für die Schatzsuche."),0xff385582);
        }else for(Site s:w.adventure.sites){
            int k=s.kind;
            boolean found=(g.book.treasures&(1<<k))!=0;
            page.tile("site"+k,(found?"★ ":"")+NAMES[k],CLUES[k],()->{
                g.map.goal=g.map.new Point(NAMES[k],"✕",0xffffca59,s.x+.5f,s.z+.5f);
                String hint=CLUES[k]+" Stell dich auf das leuchtende Feld und öffne die Schatzkarte.";
                g.message(hint);
            },found?0xff32634d:0xff77532e);
        }
        page.row("Weltkarte","Schau nach den Kreuzen.",g.map::open);
        page.row("Schatzsammlung","Deine Funde im Entdeckerbuch",this::collection);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void moonCollection(){
        PlayMenu.Page page=menu.new Page("Mondfunde · "+g.book.profile(g.book.slot),true);
        int bits=g.book.lunarFinds();
        String[] tales={"Im dunklen Fels wachsen violette Kristalle. Ein Stück davon passt in deine Basis.",
            "Ein Fenster und ein Licht zwischen Eisenplatten. Wer hat die Sonde wohl geschickt?",
            "Unter dem Krater glüht noch immer der alte Ofen. Nimm Glutstein für einen Motor mit.",
            "Hinter dem Kristallglas liegt etwas Weißes. Hat hier jemand Schnee versteckt?"};
        for(int i=0;i<Moon.FINDS.length;i++){
            boolean known=(bits&(1<<i))!=0;
            String words=known?tales[i]:"Schau bei deiner nächsten Mondreise genau hin.";
            page.tile(known?"moonFind"+i:"book",known?Moon.FINDS[i]:"Unbekannt",words,()->a.kids.say(words),known?0xff32634d:0xff484164);
        }
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void collection(){
        PlayMenu.Page page=menu.new Page("Schätze · "+g.book.profile(g.book.slot),true);
        for(int i=0;i<6;i++){
            int k=i;boolean found=(g.book.treasures&(1<<k))!=0;
            String words=found?PRIZES[k]+". Unter Wohnen kannst du diesen Schatz ausstellen.":NAMES[k]+". "+CLUES[k];
            page.tile((found?"prize":"site")+k,found?PRIZES[k]:NAMES[k],words,()->a.kids.say(words),found?0xff32634d:0xff484164);
        }
        page.row("Schatzkarte","Ziel aussuchen",this::chart);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void puzzle(Site s){
        String order=KEYS[s.symbol(0)]+", "+KEYS[s.symbol(1)]+", "+KEYS[s.symbol(2)];
        PlayMenu.Page page=menu.new Page(NAMES[s.kind]+" · "+w.adventure.step+" / 3",true);
        page.tile("clue"+s.pattern,"Reihenfolge",order,()->{a.kids.say(order);puzzle(s);},0xff514970);
        for(int i=0;i<3;i++){
            final int button=i;
            page.tile(SYMBOLS[i],KEYS[i],"Schalter drücken",()->{
                synchronized(w){
                    if(g.world!=w||w.adventure.active!=s.kind||!s.standing(w)||s.solved)return;
                    if(w.adventure.press(w,button)){
                        g.book.reward(s.kind);g.map.goal=null;
                        String words="Sesam öffne dich! "+PRIZES[s.kind]+" gefunden. Unter Wohnen kannst du deinen Schatz ausstellen.";
                        g.message(words);return;
                    }
                    if(w.adventure.step==0)g.message("Versuch es noch einmal.");
                }
                puzzle(s);
            },0xff245d57);
        }
        page.row("Zurück zum Spiel","",null);page.show();
    }
}
