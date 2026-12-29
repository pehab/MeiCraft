package de.meiapps.meicraft;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shared menu tree for creative, story and online worlds. */
final class PlayMenu {
    final GameView g;
    final MainActivity a;
    final World world;
    PlayMenu(GameView game){g=game;a=g.activity;world=g.world;}
    int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    final class Page {
        final AlertDialog dialog;
        final LinearLayout rows=new LinearLayout(a);
        Page(String title){
            rows.setOrientation(LinearLayout.VERTICAL);
            rows.setPadding(dp(12),dp(6),dp(12),dp(12));
            ScrollView scroll=new ScrollView(a);scroll.addView(rows);
            dialog=new AlertDialog.Builder(a).setTitle(title).setView(scroll).create();
            dialog.setOnDismissListener(d->a.resumePlay());
        }
        void row(String title,String hint,Runnable run){row(title,hint,run,0xff19494e);}
        void row(String title,String hint,Runnable run,int color){
            LinearLayout tile=new LinearLayout(a);tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER_VERTICAL);tile.setMinimumHeight(dp(58));
            tile.setPadding(dp(16),dp(10),dp(16),dp(10));
            GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(14));
            tile.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x55ffffff),bg,null));
            int ink=color==0xffffdb76?0xff153d42:Color.WHITE;
            TextView label=new TextView(a);label.setText(title);label.setTextSize(17);
            label.setTypeface(Typeface.DEFAULT_BOLD);label.setTextColor(ink);tile.addView(label);
            if(!hint.isEmpty()){
                TextView detail=new TextView(a);detail.setText(hint);detail.setTextSize(14);
                detail.setTextColor(ink==Color.WHITE?0xffcde6e7:ink);tile.addView(detail);
            }
            tile.setFocusable(true);
            tile.setOnClickListener(v->{dialog.dismiss();if(run!=null)a.handler.post(()->{
                if(g.world==world&&!a.busy)run.run();
            });});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0,dp(3),0,dp(3));rows.addView(tile,lp);
        }
        void show(){a.paused=true;g.clearInput();dialog.show();}
    }
    void main(OnlineSession s){
        Page p=new Page(s==null?a.active.label():s.name+" · Online");
        p.row("Weiterbauen","Zurück in die Welt",null,0xffffdb76);
        p.row("Weltkarte","Orte markieren und Ziele finden",g.map::open);
        p.row("Entdeckerbuch",g.book.summary(),g.book::open);
        p.row("Mein Zoo","Gesammelte Tiere ins Gehege setzen",()->new PetControls(g).zoo());
        p.row("Meine Haustiere","Rufen, warten lassen oder umbenennen",()->new PetControls(g).list());
        p.row("Bauwerkzeuge","Schalter, Aufzüge, Bahnen, Schiffe und Farben",this::tools);
        p.row("Baumaterial wählen","Blöcke und Vorräte",a::palette);
        if(s!=null){
            p.row("Werkbank / Werkzeuge","Herstellen und verbessern",a.online::workbench);
            p.row("Spieler / Einladung","Mit anderen spielen",a.online::players);
        }else{
            if(world.story)p.row("Story und Werkbank","Aufträge und Werkzeuge",a::storyMenu);
            else p.row(world.flying?"Laufen statt fliegen":"Fliegen statt laufen","Fortbewegung wechseln",()->{
                synchronized(world){world.flying=!world.flying;}g.resetMotion();
            });
            p.row("Spielstand speichern","",()->a.save(true));
        }
        p.row("Hilfe und Einstellungen","Spieltipps, Umschauen und Grafik",()->settings(s));
        if(s==null)p.row("Hauptmenü","Welt wechseln",a::showHome);
        else p.row("Online-Welt verlassen","Zurück zum Hauptmenü",a.online::leave);
        p.show();
    }
    void tools(){
        if(world.boat.active||world.tracks.ride.active()||g.helm.driving>=0){g.message("Erst die Fahrt beenden");return;}
        if(g.drives.editing()){g.drives.menu();return;}
        if(g.mechanics.stage>0){g.mechanics.open();return;}
        Page p=new Page("Bauwerkzeuge");
        p.row("Schalter und Türen","Blöcke bewegen und Druckplatten verbinden",g.mechanics::open);
        p.row("Aufzüge und Drehmotoren","Fahrstuhl, Riesenrad oder Karussell bauen",g.drives::menu);
        p.row("Schienen und Achterbahn","Gleise, Weichen und Stationen setzen",g.rail::menu);
        p.row("Schiff · Steuerblock","Einen Block am Schiff anvisieren oder an Bord gehen",g.helm::menu);
        p.row("Sprühdose · Name und Farbe","Beschriften und bemalen",g.art::open);
        p.row("Zurück zum Spiel","",null,0xffffdb76);p.show();
    }
    void settings(OnlineSession s){
        Page p=new Page("Hilfe und Einstellungen");
        p.row("So geht’s","Tiere, Fahrten und Bauen",this::help);
        p.row("Spielmodus",g.lookOnly?"Umschauen":"Bauen",g::playMode);
        p.row("Anzeigehilfen",g.showPlayerHints?"Namen anzeigen":"Namen ausgeblendet",g::visibilitySettings);
        p.row("Grafik",g.economy?"Sparsam · weniger Effekte":"Automatisch · passt sich dem Gerät an",()->{
            g.economy=!g.economy;
            a.getSharedPreferences("play-settings",0).edit().putBoolean("economy",g.economy).apply();
            g.message(g.economy?"Grafik sparsam":"Grafik automatisch");
        });
        if(s!=null)p.row("Online-Diagnose","Leistung und Verbindung prüfen",a.online::diagnostics);
        p.row("Zurück zum Menü","",()->main(s));
        if(s!=null&&s.owner())p.row("Online-Welt löschen","Nur für den Besitzer",()->{
            if(a.online.session==s&&s.owner())a.online.confirmDelete(s);
        },0xff80383c);
        p.show();
    }
    void help(){
        a.paused=true;
        new AlertDialog.Builder(a).setTitle("So geht’s").setMessage(
            "Links läufst du, rechts wischst du zum Umsehen. Schau Tiere und Blöcke kurz an, um dein Entdeckerbuch zu füllen. Schau ein Tier an und tippe auf »Tier«. Entdeckte Arten stehen in „Mein Zoo“ bereit. Schau auf den Boden im Gehege und wähle dort „Tier einsetzen“."+
            "\n\nAn einer Station erscheint »Einsteigen«. Am Steuerblock kannst du das Schiff steuern. Im Aufzug bringen dich die Pfeile nach oben und unten."+
            "\n\nMit + baust du, mit − baust du ab. Unter »Bauen« richtest du Schalter und Fahrzeuge ein. Zum Erkunden ohne Abbauen wähle den Spielmodus »Umschauen«.")
            .setPositiveButton("Los geht’s",null).setOnDismissListener(d->a.resumePlay()).show();
    }
}
