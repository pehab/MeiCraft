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
    void list(){
        PlayMenu.Page page=menu.new Page("Meine Haustiere");
        ArrayList<Pets.Pet> copy;
        synchronized(w){copy=new ArrayList<>(w.pets.all.values());}
        int count=0;
        for(Pets.Pet p:copy)if(p.owner==w.pets.local){
            count++;
            page.row(p.name,p.model.name()+" · "+Pets.MODES[p.mode]+(p.mode==Pets.FOLLOW?"":" · X "+p.x+" / Z "+p.z),()->manage(p,false));
        }
        page.row(count==0?"So findest du einen Freund":"Zurück zum Spiel",count==0?
            "Schau ein Tier an, tippe auf „Tier“ und gib ihm ein Leckerli.":"",null,0xffffdb76);
        page.show();
    }
    void manage(Pets.Pet p,boolean close){
        boolean mine=p.owner==w.pets.local;
        PlayMenu.Page page=menu.new Page(p.name+" · "+p.model.name());
        if(close)page.row("Streicheln","",()->stroke(p.model),0xffffdb76);
        if(mine){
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
        new AlertDialog.Builder(a).setTitle(p.name+" freilassen?")
            .setMessage("Das Tier wird wieder wild und verliert seinen Namen.")
            .setNegativeButton("Behalten",null).setPositiveButton("Freilassen",(d,i)->save(p,null))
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
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Wie soll dein Tier heißen?").setView(text)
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
        a.save();g.message(next==null?"Zurück in der Wildnis":next.name+" · "+Pets.MODES[next.mode]);
    }
}
