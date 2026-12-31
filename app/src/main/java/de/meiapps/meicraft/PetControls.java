package de.meiapps.meicraft;

import android.app.AlertDialog;
import android.text.InputFilter;
import android.widget.EditText;
import java.util.ArrayList;

/** All pet menus share the world's ordinary pause and return behavior. */
final class PetControls {
    final GameView g;
    final World w;
    final MainActivity a;
    final PlayMenu menu;
    PetControls(GameView game){g=game;w=g.world;a=g.activity;menu=new PlayMenu(g);}
    void interact(Wildlife.Animal animal){
        if(animal.pet!=null){manage(animal.pet,true);return;}
        PlayMenu.Page page=menu.new Page(animal.name());
        page.row("Für den Zoo gesammelt","Schau im Gehege auf den Boden und wähle im Menü „Mein Zoo“.",this::zoo,0xffffdb76);
        if(animal.kind>=Habitats.FISH){
            page.row("Begrüßen",Habitats.HINTS[animal.kind-Habitats.FISH],()->stroke(animal));
            page.row("Zurück zum Spiel","",null);page.show();return;
        }
        page.row("Streicheln","Eine kleine Freude machen",()->stroke(animal));
        page.row("Leckerli geben","Zähmen und einen Namen aussuchen",()->name(animal,null),0xffffdb76);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void stroke(Wildlife.Animal animal){
        synchronized(w){g.message(w.wildlife.stroke(animal,g.art.now()));}
    }
    void zoo(){
        int known=0;
        for(int i=0;i<=Habitats.CHAMELEON;i++)if(Zoo.known(g.book.bits,i))known++;
        PlayMenu.Page page=menu.new Page("Mein Zoo · "+g.book.profile(g.book.slot));
        page.row("Tier einsetzen",known+" von "+(Habitats.CHAMELEON+1)+" Arten gesammelt · Schau vorher ins Gehege.",this::collection,0xffffdb76);
        page.tile("heart","Wie bekomme ich Tierbabys?","Wähle eine Tierart für die Anleitung",this::babyGuide,0xff88455e);
        ArrayList<Pets.Pet> copy;
        synchronized(w){copy=new ArrayList<>(w.pets.all.values());}
        for(Pets.Pet p:copy)if(p.mode==Pets.ZOO){
            String where=" · X "+p.x+" / Z "+p.z;
            long left=p.remaining(System.currentTimeMillis());
            if(left>0)where=" · Groß in "+Garden.timeLeft(left)+where;
            boolean ok;
            synchronized(w){ok=Zoo.suitable(w,p.kind,p.x,p.y,p.z);}
            page.tile("animal"+p.kind,p.name,p.model.name()+where+(ok?"":" · Platz prüfen"),()->manage(p,false),0xff19494e);
        }
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void babyGuide(){
        PlayMenu.Page page=menu.new Page("Wie bekomme ich Tierbabys?",true);
        for(int i=0;i<=Habitats.CHAMELEON;i++){
            int kind=i;
            page.tile("animal"+kind,Discovery.title(Habitats.entry(kind)),"Was braucht dieses Tier?",
                ()->babyHelp(kind,this::babyGuide,""),0xff215b7a);
        }
        page.row("Zurück","",this::zoo);page.show();
    }
    void babyHelp(int kind,Runnable back,String problem){
        String animal=Discovery.title(Habitats.entry(kind));
        PlayMenu.Page page=menu.new Page(animal+" · Nachwuchs");
        if(!problem.isEmpty()){
            page.tile("heart","Das fehlt noch",problem,()->a.kids.say(problem),0xff88455e);
            a.kids.hint(problem);
        }
        if(!Zoo.breedable(kind)){
            String unique="Das Einhorn bleibt einmalig und bekommt keine Babys.";
            page.tile("animal"+kind,"Einzigartig",unique,()->a.kids.say(unique),0xff514970);
        }else{
            Zoo.Nursery rule=Zoo.NURSERY[kind];
            String[] icons={"animal"+kind,rule.icon(),rule.farm()?"block1":"block"+rule.floor,"heart"};
            String[] steps={"Zwei eigene Tiere","Das braucht das Gehege","Platz für das Baby","Nachwuchs"};
            String[] tips={
                "Setze über Mein Zoo zwei eigene erwachsene Tiere dieser Art ein. Gezähmte Haustiere zählen nicht.",
                rule.need()+" Partner und Umgebung dürfen höchstens fünf Blöcke entfernt und eine Stufe höher oder tiefer sein.",
                rule.space()+" Wähle dieselbe Höhe und lass den Platz frei von Pflanzen und anderen Tieren.",
                "Wähle in Mein Zoo ein Elternteil und tippe auf Nachwuchs. Nach 36 Stunden, auch wenn das Spiel geschlossen ist, ist das Kleine groß. Erst dann geht es wieder."
            };
            for(int i=0;i<steps.length;i++){
                String title=(i+1)+". "+steps[i],tip=tips[i];
                page.tile(icons[i],title,tip,()->a.kids.say(title+". "+tip),0xff215b7a);
            }
        }
        page.row("Zurück","",back);
        page.row("Zurück zum Spiel","",null);page.show();
    }
    void collection(){
        PlayMenu.Page page=menu.new Page("Tier einsetzen",true);
        int[] hit;
        synchronized(w){hit=w.ray(6);}
        for(int i=0;i<=Habitats.CHAMELEON;i++){
            int kind=i,entry=Habitats.entry(kind);
            if(Zoo.known(g.book.bits,kind)){
                page.tile("animal"+kind,Discovery.title(entry),Zoo.tip(kind),()->place(kind,hit,null),0xff19494e);
            }
        }
        page.row("Weitere Tiere sammeln","Schau ein Tier kurz an oder tippe auf „Tier“. Dein Buch gilt in allen Welten.",g.book::open);
        page.row("Zurück","",this::zoo);page.show();
    }
    void place(int kind,int[] hit,Pets.Pet old){
        synchronized(w){
            try{save(old,Zoo.place(w,g.book.bits,kind,hit,old));}
            catch(IllegalArgumentException ex){a.toast(ex.getMessage());}
        }
    }
    void list(){
        PlayMenu.Page page=menu.new Page("Meine Haustiere");
        ArrayList<Pets.Pet> copy;
        synchronized(w){copy=new ArrayList<>(w.pets.all.values());}
        int count=0;
        for(Pets.Pet p:copy)if(p.mode!=Pets.ZOO&&p.owner==w.pets.local){
            count++;
            page.tile("animal"+p.kind,p.name,p.model.name()+" · "+Pets.MODES[p.mode]+(p.mode==Pets.FOLLOW?"":" · X "+p.x+" / Z "+p.z),()->manage(p,false),0xff19494e);
        }
        page.row(count==0?"So findest du einen Freund":"Zurück zum Spiel",count==0?
            "Schau ein Tier an, tippe auf „Tier“ und gib ihm ein Leckerli.":"",null,0xffffdb76);
        page.show();
    }
    void manage(Pets.Pet p,boolean close){
        boolean mine=p.owner==w.pets.local;
        PlayMenu.Page page=menu.new Page(p.name+" · "+p.model.name());
        if(close)page.row("Streicheln","",()->stroke(p.model),0xffffdb76);
        if(mine&&p.mode==Pets.ZOO){
            int[] hit;
            synchronized(w){hit=w.ray(6);}
            if(Zoo.breedable(p.kind)){
                long left=p.remaining(System.currentTimeMillis());
                if(left>0)page.tile("heart","Jungtier","Groß in "+Garden.timeLeft(left),()->a.kids.say("Groß in "+Garden.timeLeft(left)),0xff88455e);
                else page.tile("heart","Nachwuchs",Zoo.NURSERY[p.kind].need(),()->{
                    try{
                        Pets.Pet baby;
                        synchronized(w){baby=Zoo.offspring(w,p,System.currentTimeMillis());}
                        save(null,baby);
                    }catch(IllegalArgumentException ex){babyHelp(p.kind,()->manage(p,false),ex.getMessage());}
                },0xff88455e);
            }
            page.tile("book","Wie bekomme ich Tierbabys?",p.model.name(),()->babyHelp(p.kind,()->manage(p,false),""),0xff215b7a);
            page.row("Hierher umsetzen",Zoo.tip(p.kind),()->place(p.kind,hit,p));
            page.row("Umbenennen","Neuen Namen aussuchen",()->name(p.model,p));
            page.row("Aus dem Zoo nehmen","Die Art bleibt in deiner Sammlung.",()->release(p));
        }else if(mine){
            page.tile("heart","Tierbabys im Zoo","Für Nachwuchs brauchst du zwei Tiere aus Mein Zoo.",()->babyHelp(p.kind,()->manage(p,false),""),0xff88455e);
            String[] hints={"Komm mit mir!","Bleib an dieser Stelle","Erkunde die Umgebung"};
            for(int i=0;i<3;i++){
                final int cmd=i;
                page.row(Pets.MODES[i],(p.mode==i?"Jetzt aktiv · ":"")+hints[i],()->command(p,p.name,cmd));
            }
            page.row("Umbenennen","Neuen Namen aussuchen",()->name(p.model,p));
            page.row("Freilassen","Zurück in die Wildnis",()->release(p));
        }
        page.row("Zurück zum Spiel",mine?"":"Dieses Tier gehört einem Mitspieler.",null);page.show();
    }
    void release(Pets.Pet p){
        a.paused=true;
        new Kids.Builder(a).setTitle(p.name+(p.mode==Pets.ZOO?" aus dem Zoo nehmen?":" freilassen?"))
            .setMessage(p.mode==Pets.ZOO?"Die Art bleibt in deiner Sammlung.":"Das Tier wird wieder wild und verliert seinen Namen.")
            .setNegativeButton("Behalten",null).setPositiveButton(p.mode==Pets.ZOO?"Herausnehmen":"Freilassen",(d,i)->save(p,null))
            .setOnDismissListener(d->a.resumePlay()).show();
    }
    void command(Pets.Pet p,String name,int mode){
        synchronized(w){save(p,p.change(w.pets.local,name,mode));}
    }
    void name(Wildlife.Animal animal,Pets.Pet old){
        a.paused=true;g.clearInput();
        EditText text=new EditText(a);text.setSingleLine(true);
        text.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
        text.setText(old==null?new String[]{"Wölkchen","Hoppel","Sunny","Balu","Mimi"}[animal.kind]:old.name);
        text.selectAll();
        AlertDialog dialog=new Kids.Builder(a).setTitle("Wie soll dein Tier heißen?").setView(a.kids.dice(text,Kids.PETS,false))
            .setPositiveButton(old==null?"Füttern und zähmen":"Speichern",null).setNegativeButton("Abbrechen",null)
            .setOnDismissListener(d->a.resumePlay()).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                String value=Pets.clean(text.getText().toString());
                if(old!=null)command(old,value,old.mode);
                else synchronized(w){
                    Pets.Pet p=new Pets.Pet(Pets.id(animal.x,animal.z),animal.kind,w.pets.local,value,Pets.FOLLOW,
                        (int)animal.px,animal.y,(int)animal.pz);
                    save(null,p);
                }
                dialog.dismiss();
            }catch(IllegalArgumentException ex){text.setError(ex.getMessage());}
        });
    }
    void save(Pets.Pet old,Pets.Pet next){
        if(w!=g.world)return;
        synchronized(w){
            int id=old==null?next.id:old.id;
            if(w.pets.all.get(id)!=old||old!=null&&old.owner!=w.pets.local){g.message("Tierliste erneut öffnen");return;}
            if(w.online){
                OnlineSession s=a.online==null?null:a.online.session;
                if(s==null||s.world!=w||!s.healthy||s.streaming||!(s.modern instanceof OnlineV6)){
                    g.message("Bitte auf die Verbindung warten");return;
                }
                try{((OnlineV6)s.modern).pet(old,next);}catch(IllegalArgumentException e){g.message(e.getMessage());}
                return;
            }
            if(next==null){w.pets.all.remove(id);w.wildlife.cx=-1;}
            else w.pets.install(w,next);
            w.revision++;
        }
        a.save();g.message(next==null?(old.mode==Pets.ZOO?"Zurück in der Sammlung":"Zurück in der Wildnis"):next.name+" · "+Pets.MODES[next.mode]);
    }
}
