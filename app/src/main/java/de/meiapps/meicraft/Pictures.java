package de.meiapps.meicraft;

import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import java.util.HashMap;
import java.util.Locale;

/** Original block icons on a 32-unit grid, rasterized only when a menu needs them. */
final class Pictures {
    final MainActivity a;
    final HashMap<String,Bitmap> cache=new HashMap<>();
    static final int CREAM=0xfffff1cf,GOLD=0xffffc74c,INK=0xff173842,RED=0xfff16c59,
        LEAF=0xff83d257,WOOD=0xffa66335,SEA=0xff45bad4,BLUE=0xff3976ab,WHITE=0xfff8fffd;
    Pictures(MainActivity a){this.a=a;}
    BitmapDrawable icon(String key,int size){
        String id=key+"#"+size;
        Bitmap image=cache.get(id);
        if(image==null){
            int px=a.kids.dp(size);
            image=Bitmap.createBitmap(px,px,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(image);c.scale(px/32f,px/32f);paint(c,key);
            cache.put(id,image);
        }
        BitmapDrawable d=new BitmapDrawable(a.getResources(),image);
        d.setFilterBitmap(false);d.setBounds(0,0,image.getWidth(),image.getHeight());return d;
    }
    static String key(String title){
        String t=title.toLowerCase(Locale.GERMAN);
        if(t.contains("löschen")||t.contains("entfernen")||t.startsWith("freilassen")||t.contains("herausnehmen"))return "bin";
        if(t.startsWith("abbrechen")||t.startsWith("schließen"))return "cancel";
        if(t.startsWith("zurück")||t.startsWith("verlassen"))return "back";
        if(t.contains("weiterbauen")||t.equals("spielen")||t.equals("los geht’s"))return "play";
        if(t.contains("hauptmenü")||t.contains("welt verlassen"))return "home";
        if(t.contains("karte")||t.equals("ziele"))return "map";
        if(t.contains("buch")||t.contains("auftrag")||t.contains("story und"))return "book";
        if(t.contains("zoo")||t.contains("tier einsetzen"))return "zoo";
        if(t.contains("haustier")||t.contains("streicheln")||t.contains("folgen")||t.contains("begrüßen"))return "paw";
        if(t.contains("leckerli"))return "heart";
        if(t.contains("warten"))return "stop";
        if(t.contains("freilaufen")||t.contains("laufen statt"))return "walk";
        if(t.contains("fliegen"))return "fly";
        if(t.contains("baumaterial"))return "pack";
        if(t.contains("werkbank")||t.contains("werkzeug verbessern"))return "bench";
        if(t.contains("spieler")||t.contains("gemeinsam")||t.contains("beitreten"))return "friends";
        if(t.contains("neue welt")||t.contains("neue online"))return "new";
        if(t.contains("verwalten"))return "world";
        if(t.contains("empfangen")||t.contains("scannen"))return "scan";
        if(t.contains("teilen")||t.contains("qr"))return "qr";
        if(t.contains("speichern")||t.contains("spielstand"))return "save";
        if(t.contains("schiff")||t.contains("steuerblock"))return "boat";
        if(t.contains("schiene")||t.contains("achterbahn"))return "rail";
        if(t.contains("aufzug")||t.contains("aufzüge")||t.contains("motor"))return "lift";
        if(t.contains("schalter")||t.contains("tür")||t.contains("druckplatte"))return "switch";
        if(t.contains("farbe")||t.contains("sprühen"))return "paint";
        if(t.contains("bauwerkzeuge")||t.contains("mechanik"))return "hammer";
        if(t.contains("einstellung")||t.contains("grafik"))return "gear";
        if(t.contains("vorlesen")||t.contains("sprach"))return "sound";
        if(t.contains("hilfe")||t.contains("steuerung")||t.contains("so geht"))return "help";
        if(t.contains("name")||t.contains("benennen"))return "pencil";
        if(t.contains("spielmodus")||t.contains("umschauen"))return "eye";
        if(t.contains("update"))return "down";
        if(t.startsWith("kreativ"))return "pack";
        if(t.startsWith("story"))return "book";
        if(t.contains("öffnen")||t.contains(" · kreativ")||t.contains(" · story"))return "world";
        if(t.equals("ok")||t.contains("erstellen")||t.contains("verbinden")||t.contains("fertig"))return "yes";
        return "star";
    }
    static final String[] SYMBOLS={"play","back","yes","cancel","sound","help","gear","heart","walk","fly","down","eye","paw","star"};
    static final String[] MASKS={
        "0100000/0110000/0111100/0111111/0111100/0110000/0100000",
        "0000000/0010000/0110000/1111111/0110001/0010001/0000011",
        "0000000/0000011/0000111/1001110/1111100/0111000/0010000",
        "1100011/1110111/0111110/0011100/0111110/1110111/1100011",
        "0001000/0011010/1111001/1111101/1111001/0011010/0001000",
        "0111110/1100011/0000011/0001110/0001000/0000000/0001000",
        "0011100/1111111/1100011/1100011/1100011/1111111/0011100",
        "0000000/0110110/1111111/1111111/0111110/0011100/0001000",
        "0001100/0011100/0001100/0010000/0010011/1111111/1111100",
        "0000011/0001111/0111100/1111111/1111100/1110000/1000000",
        "0011100/0011100/0011100/1111111/0111110/0011100/0001000",
        "0000000/0011100/0111110/1100011/0111110/0011100/0000000",
        "0010100/0010100/1000001/1001001/0011100/0111110/0111110",
        "0001000/0011100/1111111/0111110/0011100/0110110/0100010"};
    final Paint p=new Paint();
    void box(Canvas c,int color,int x,int y,int w,int h){
        p.setColor(color);c.drawRect(x,y,x+w,y+h,p);
    }
    void paint(Canvas c,String key){
        if(key.equals("homePoint")){paint(c,"village");box(c,GOLD,14,9,4,4);return;}
        if(key.equals("flagHome")){paint(c,"fun5");return;}
        if(key.startsWith("season")){
            int n=key.charAt(6)-'0';
            if(n==0){paint(c,"cancel");return;}
            if(n==1){
                for(int j=0;j<4;j++){c.save();c.rotate(j*90,16,16);box(c,0xffffa7cd,12,2,8,11);c.restore();}
                box(c,GOLD,11,11,10,10);
            }else if(n==2){paint(c,"fun11");box(c,GOLD,10,10,12,12);}
            else if(n==3){for(int j=0;j<6;j++)box(c,j%2==0?RED:GOLD,4+j*3,15-j*2,8,9);box(c,WOOD,3,24,5,4);}
            else if(n==4){for(int j=0;j<4;j++){c.save();c.rotate(j*45,16,16);box(c,WHITE,14,2,4,28);c.restore();}}
            else{box(c,LEAF,3,3,12,12);box(c,GOLD,17,3,12,12);box(c,RED,3,17,12,12);box(c,WHITE,17,17,12,12);}
            return;
        }
        if(key.equals("room13"))key="fun0";
        if(key.startsWith("fun")){
            int k=Integer.parseInt(key.substring(3));
            switch(k){
                case 0:
                    box(c,LEAF,2,20,28,5);box(c,CREAM,5,25,4,5);box(c,CREAM,23,25,4,5);
                    box(c,GOLD,14,4,4,13);
                    for(int i=0;i<4;i++)box(c,GOLD,8+2*i,9-2*i,16-4*i,2);break;
                case 1:
                    box(c,CREAM,3,5,4,24);
                    for(int i=0;i<6;i++)box(c,SEA,5+4*i,5+3*i,5,6);
                    box(c,BLUE,14,26,17,3);break;
                case 2:case 3:
                    box(c,CREAM,2,6,28,4);box(c,CREAM,2,8,4,20);box(c,CREAM,26,8,4,20);
                    if(k==2){box(c,GOLD,10,9,2,14);box(c,GOLD,20,9,2,14);box(c,RED,9,22,14,4);}
                    else{box(c,WHITE,12,19,8,8);box(c,INK,14,21,4,4);}break;
                case 4:
                    box(c,INK,9,1,14,30);box(c,RED,13,3,6,6);box(c,GOLD,13,13,6,6);box(c,LEAF,13,23,6,6);break;
                case 5:case 6:
                    box(c,CREAM,4,3,3,27);
                    for(int j=0;j<12;j++)box(c,k==5?GOLD:((j+j/4)%2==0?INK:WHITE),7+j%4*5,4+j/4*5,5,5);break;
                case 7:case 8:
                    box(c,WHITE,1,3,30,3);box(c,WHITE,14,6,4,8);box(c,GOLD,5,23,22,4);
                    box(c,GOLD,5,12,4,12);
                    if(k==7){box(c,SEA,9,13,18,10);box(c,RED,4,10,24,4);}
                    else box(c,CREAM,14,11,3,13);break;
                case 9:
                    box(c,WHITE,6,2,20,28);box(c,WHITE,2,6,28,20);box(c,INK,12,12,8,8);
                    for(int i=0;i<4;i++)box(c,INK,5+17*(i%2),5+17*(i/2),5,5);break;
                case 10:
                    box(c,LEAF,2,16,28,13);box(c,LEAF,6,10,20,8);
                    for(int i=0;i<2;i++){box(c,WHITE,7+i*10,8,8,10);box(c,INK,10+i*10,12,4,5);}break;
                case 11:
                    for(int i=0;i<8;i++){
                        c.save();c.rotate(i*45,16,16);box(c,i%2==0?GOLD:RED,14,2,4,8);c.restore();
                    }
                    box(c,WHITE,13,13,6,6);break;
            }
            return;
        }
        if(key.equals("village")){
            box(c,CREAM,4,14,24,15);box(c,WOOD,13,18,6,11);
            for(int j=0;j<5;j++)box(c,RED,1+j*3,13-j*3,30-j*6,3);
            box(c,SEA,6,17,5,6);box(c,SEA,21,17,5,6);return;
        }
        if(key.startsWith("person")){
            int job=key.charAt(6)-'0',shirt=0xff000000|Village.COLOR[job];
            box(c,shirt,5,22,22,9);box(c,0xffffc390,7,7,18,15);
            box(c,INK,10,12,3,4);box(c,INK,19,12,3,4);box(c,WOOD,14,19,5,2);
            box(c,shirt,6,3,20,6);box(c,job==0?GOLD:shirt,job==0?1:4,8,job==0?30:24,3);
            if(job==2)box(c,GOLD,14,3,4,5);
            if(job==3)box(c,WOOD,8,18,16,5);
            return;
        }
        if(key.startsWith("trade")){
            int[] d=Village.DEAL[key.charAt(5)-'0'];
            for(int j=0;j<2;j++){
                c.save();c.translate(j*17,8);c.scale(.49f,.49f);paint(c,"block"+d[2*j]);c.restore();
            }
            box(c,GOLD,9,26,13,2);box(c,GOLD,19,24,2,6);return;
        }
        if(key.equals("stopSpeech")){box(c,WHITE,6,6,20,20);return;}
        if(key.startsWith("clue")){
            int pattern=Integer.parseInt(key.substring(4));
            for(int j=0;j<3;j++){
                int k=(pattern%3+(pattern<3?j:2*j))%3;
                c.save();c.translate(j*10.6f,10);c.scale(.34f,.34f);paint(c,TreasureHunt.SYMBOLS[k]);c.restore();
            }
            return;
        }
        if(key.equals("room12"))key="prize0";
        if(key.equals("treasure")){
            box(c,CREAM,2,4,28,24);box(c,LEAF,4,6,9,10);box(c,SEA,14,18,14,7);
            for(int j=0;j<5;j++){box(c,RED,17+j*2,6+j*2,3,3);box(c,RED,25-j*2,6+j*2,3,3);}
            box(c,WOOD,5,21,3,3);box(c,WOOD,10,19,3,3);box(c,WOOD,13,15,3,3);return;
        }
        if(key.startsWith("site")){
            int k=key.charAt(4)-'0';
            if(k==2){paint(c,"boat");box(c,SEA,1,25,30,4);return;}
            if(k==4){paint(c,"garden4");box(c,WOOD,8,11,16,10);box(c,CREAM,14,13,5,5);return;}
            if(k==3){for(int i=0;i<6;i++)box(c,GOLD,2+i*2,24-i*4,28-i*4,4);}
            else if(k==5){box(c,SEA,1,24,30,5);box(c,CREAM,3,21,26,4);box(c,WOOD,7,5,6,16);box(c,WOOD,20,11,5,10);return;}
            else{box(c,0xff849199,2,11,28,16);box(c,0xffa4b7bc,6,5,20,10);}
            box(c,INK,11,15,10,12);
            if(k==1){box(c,WOOD,6,9,20,4);box(c,WOOD,7,13,4,14);box(c,WOOD,21,13,4,14);}
            if(k==0){box(c,0xffb870df,6,20,4,8);box(c,0xffd5a5fe,22,17,5,11);}
            return;
        }
        if(key.startsWith("prize")){
            int k=key.charAt(5)-'0',tint=0xff000000|Adventure.COLORS[k];
            box(c,tint,6,8,20,14);box(c,tint,10,4,12,22);box(c,WHITE,10,8,5,5);
            if(k==1){box(c,INK,9,13,5,5);box(c,INK,18,13,5,5);box(c,INK,15,22,2,5);}
            if(k==5){box(c,WOOD,10,10,11,3);box(c,WOOD,18,11,3,9);box(c,WOOD,12,17,6,3);}
            box(c,WOOD,4,27,24,4);return;
        }
        if(key.equals("anchor")){
            box(c,CREAM,12,2,8,7);box(c,INK,14,4,4,3);box(c,CREAM,14,8,4,20);box(c,CREAM,6,11,20,3);
            box(c,CREAM,7,23,18,4);box(c,CREAM,4,18,5,7);box(c,CREAM,23,18,5,7);return;
        }
        if(key.equals("wheel")){
            box(c,INK,4,7,24,18);box(c,INK,7,4,18,24);box(c,CREAM,10,10,12,12);box(c,BLUE,14,14,4,4);return;
        }
        if(key.equals("truck")||key.equals("train")||key.equals("freight")||key.equals("coach")){
            box(c,INK,2,21,28,4);
            for(int i=0;i<2;i++){box(c,INK,5+15*i,22,7,7);box(c,CREAM,7+15*i,24,3,3);}
            if(key.equals("train")){
                box(c,RED,3,6,13,16);box(c,CREAM,6,8,7,6);box(c,GOLD,14,13,15,9);
                box(c,INK,22,7,5,6);box(c,INK,20,5,9,3);box(c,GOLD,1,3,17,3);
            }else if(key.equals("truck")){
                box(c,SEA,3,8,15,14);box(c,GOLD,19,12,10,10);box(c,INK,21,13,7,5);
            }else if(key.equals("coach")){
                box(c,SEA,2,7,28,15);
                for(int i=0;i<3;i++)box(c,CREAM,4+i*9,9,6,7);
            }else{
                box(c,GOLD,6,7,20,11);box(c,WOOD,2,14,28,8);box(c,INK,7,15,3,7);box(c,INK,22,15,3,7);
            }
            return;
        }
        if(key.startsWith("finish")){
            int f=Integer.parseInt(key.substring(6));
            box(c,INK,2,4,28,25);box(c,0xff000000|Furniture.COLORS[f],3,3,26,24);
            if(f<3)for(int i=1;i<4;i++)box(c,0x77512912,3,3+i*6,26,1);
            box(c,0x55ffffff,5,5,21,2);return;
        }
        if(key.startsWith("room")){
            int k=Integer.parseInt(key.substring(4)),dark=0xff633922;
            switch(k){
                case Furniture.BED:
                    box(c,dark,2,11,4,17);box(c,dark,26,17,4,11);box(c,WOOD,3,20,26,4);
                    box(c,WHITE,6,14,7,6);box(c,RED,13,13,16,7);break;
                case Furniture.CHAIR:case Furniture.TABLE:
                    for(int i=0;i<2;i++)box(c,dark,5+i*18,16,4,12);
                    box(c,WOOD,2,13,28,5);
                    if(k==Furniture.CHAIR){box(c,WOOD,4,3,4,11);box(c,GOLD,4,3,16,5);}
                    break;
                case Furniture.SOFA:
                    box(c,dark,4,19,24,8);box(c,BLUE,4,7,24,15);box(c,SEA,6,15,20,6);
                    box(c,BLUE,1,13,5,10);box(c,BLUE,26,13,5,10);break;
                case Furniture.CUPBOARD:case Furniture.SHELF:case Furniture.DOOR:
                    box(c,dark,5,2,22,28);box(c,WOOD,7,4,18,24);
                    if(k==Furniture.SHELF){
                        for(int j=0;j<3;j++){
                            box(c,dark,7,10+8*j,18,2);
                            for(int i=0;i<4;i++)box(c,0xff000000|Furniture.COLORS[(i+j)%5+2],8+4*i,5+8*j,3,5);
                        }
                    }else if(k==Furniture.CUPBOARD){
                        box(c,dark,15,4,2,24);box(c,GOLD,11,15,3,4);box(c,GOLD,18,15,3,4);
                    }else{box(c,SEA,10,6,12,9);box(c,GOLD,20,18,4,4);}
                    break;
                case Furniture.WINDOW:case Furniture.CURTAIN:
                    box(c,WOOD,3,4,26,24);box(c,SEA,5,6,22,20);box(c,WHITE,15,6,2,20);box(c,WHITE,5,15,22,2);
                    if(k==Furniture.CURTAIN){box(c,GOLD,1,2,30,3);box(c,RED,2,5,8,24);box(c,RED,22,5,8,24);}
                    break;
                case Furniture.LAMP:
                    box(c,WOOD,14,12,4,15);box(c,dark,8,25,16,4);
                    box(c,GOLD,7,4,18,11);box(c,GOLD,4,10,24,7);box(c,CREAM,12,17,8,3);break;
                case Furniture.RUG:
                    box(c,CREAM,2,6,28,20);box(c,RED,4,7,24,18);box(c,GOLD,7,10,18,12);box(c,RED,10,12,12,8);break;
                case Furniture.CHEST:
                    box(c,WOOD,2,6,28,21);box(c,dark,6,6,3,21);box(c,dark,23,6,3,21);
                    box(c,dark,2,13,28,3);box(c,GOLD,13,12,6,8);break;
                default:break;
            }
            return;
        }
        if(key.startsWith("garden")){
            int k=Integer.parseInt(key.substring(6)),color=0xff000000|Garden.COLOR[k];
            if(k>=Garden.HIVE){
                box(c,color,4,5,24,22);
                for(int j=0;j<3;j++)box(c,0xff613627,4,10+6*j,24,2);
                if(k==Garden.HIVE){box(c,WOOD,2,3,28,4);box(c,INK,12,17,8,6);}
            }else if(k>=4&&k<=6){
                box(c,WOOD,13,16,6,14);box(c,0xff37863d,3,7,26,13);box(c,LEAF,8,2,16,9);
                box(c,color,6,12,5,5);box(c,color,20,10,5,6);box(c,color,12,5,5,5);
            }else if(k==0){
                for(int j=0;j<3;j++){box(c,color,8+j*7,8,2,22);box(c,GOLD,6+j*7,3+j*2,6,12);}
            }else if(k<4){
                box(c,LEAF,10,2,5,9);box(c,LEAF,16,5,8,6);
                box(c,color,k==1?10:4,10,k==1?12:24,13);box(c,color,k==1?14:9,23,k==1?5:14,5);
                if(k==3)for(int j=0;j<3;j++)box(c,CREAM,8+j*6,14+j%2*4,2,3);
                if(k==2)box(c,WOOD,14,10,3,18);
            }else{
                box(c,LEAF,14,11,4,17);box(c,LEAF,4,19,24,6);
                if(k==Garden.LILY)box(c,SEA,1,25,30,4);
                box(c,color,6,9,20,8);box(c,color,12,3,8,20);
                if(k!=Garden.BUSH)box(c,GOLD,13,10,6,6);
            }
            return;
        }
        if(key.startsWith("block")){
            int b=Integer.parseInt(key.substring(5)),tile=Materials.tile(b);
            Bitmap atlas=a.game.hud.atlas;
            box(c,INK,4,5,25,25);box(c,GameView.COLORS[b],3,3,24,24);
            if(atlas!=null)c.drawBitmap(atlas,new Rect(tile*32,0,tile*32+32,32),new Rect(3,3,27,27),null);
            box(c,0x55ffffff,3,3,24,3);box(c,0x44000000,23,6,4,21);return;
        }
        if(key.startsWith("animal")){animal(c,Integer.parseInt(key.substring(6)));return;}
        if(key.startsWith("land")){scene(c,key.charAt(4)-'0');return;}
        if(key.startsWith("world")){scene(c,0);return;}
        for(int i=0;i<SYMBOLS.length;i++)if(SYMBOLS[i].equals(key)){
            String pattern=MASKS[i];
            int ink=i==0||i==2?LEAF:i==3||i==7?RED:i==4||i==9?SEA:i==6?CREAM:GOLD;
            for(int j=0;j<pattern.length();j++)if(pattern.charAt(j)=='1'){
                int x=2+j%8*4,y=1+j/8*4;
                box(c,INK,x,y+2,4,4);box(c,ink,x,y,4,4);
            }
            if(i==6)box(c,SEA,12,11,8,8);
            if(i==11)box(c,INK,14,13,4,4);
            return;
        }
        switch(key){
            case "zoo":animal(c,11);break;
            case "new":scene(c,0);box(c,INK,16,15,16,16);box(c,GOLD,22,17,4,12);box(c,GOLD,18,21,12,4);break;
            case "home":
                box(c,CREAM,6,14,20,15);box(c,WOOD,13,20,6,9);
                for(int i=0;i<5;i++)box(c,RED,2+3*i,14-3*i,28-6*i,3);break;
            case "map":
                box(c,CREAM,2,6,28,21);box(c,LEAF,4,8,8,8);box(c,LEAF,19,17,9,7);
                for(int i=0;i<5;i++)box(c,SEA,5+3*i,23-4*i,5,5);
                box(c,RED,18,3,10,9);box(c,RED,21,12,4,4);box(c,WHITE,21,6,4,3);break;
            case "book":
                box(c,RED,2,6,28,22);box(c,CREAM,3,4,12,20);box(c,WHITE,17,4,12,20);
                for(int i=0;i<3;i++){box(c,WOOD,5,8+i*5,8,2);box(c,WOOD,19,8+i*5,8,2);}break;
            case "pack":
                box(c,WOOD,10,2,12,8);box(c,INK,13,4,6,4);box(c,WOOD,4,8,24,21);box(c,GOLD,6,7,20,10);
                box(c,0xffdc9044,7,20,18,7);box(c,CREAM,14,14,4,6);break;
            case "bench":
                box(c,WOOD,5,10,22,19);box(c,INK,10,18,12,12);box(c,GOLD,2,6,28,7);
                for(int i=0;i<3;i++)box(c,WOOD,7+i*8,6,2,7);break;
            case "friends":
                for(int i=0;i<2;i++){int x=2+14*i;box(c,i==0?SEA:RED,x,16,14,12);box(c,CREAM,x+1,4,12,12);
                    box(c,WOOD,x+1,4,12,4);box(c,INK,x+3,10,2,3);box(c,INK,x+9,10,2,3);}break;
            case "save":box(c,SEA,4,3,24,26);box(c,INK,10,3,13,9);box(c,WHITE,8,16,16,13);box(c,BLUE,10,19,12,2);break;
            case "switch":box(c,WOOD,5,19,22,9);for(int i=0;i<5;i++)box(c,CREAM,11+2*i,16-3*i,5,5);box(c,RED,18,2,9,8);break;
            case "moonFind0":
                for(int i=0;i<3;i++){int x=3+i*9,y=i==1?3:12;
                    box(c,0xff884ddd,x,y+3,8,25-y);box(c,0xffd7b4ff,x+2,y,4,19-y/2);}
                box(c,INK,2,27,29,3);break;
            case "moonFind1":
                box(c,WHITE,15,4,2,24);box(c,BLUE,1,10,30,12);
                box(c,INK,10,8,12,16);box(c,GOLD,12,11,8,9);box(c,RED,13,2,6,4);break;
            case "moonFind2":
                box(c,INK,3,6,26,23);box(c,RED,7,16,18,11);
                box(c,GOLD,10,12,11,14);box(c,GOLD,14,7,4,7);box(c,CREAM,14,20,5,6);break;
            case "moonFind3":
                box(c,BLUE,6,3,20,26);box(c,BLUE,2,8,28,16);
                box(c,WHITE,14,5,4,22);box(c,WHITE,6,14,20,4);
                for(int i=0;i<5;i++){box(c,WHITE,7+4*i,7+4*i,3,3);box(c,WHITE,23-4*i,7+4*i,3,3);}break;
            case "earth":
                box(c,BLUE,7,3,18,26);box(c,BLUE,3,7,26,18);
                box(c,WHITE,10,2,12,4);box(c,SEA,5,10,11,6);box(c,SEA,11,14,7,9);
                box(c,SEA,21,9,7,8);box(c,WHITE,10,26,12,4);break;
            case "rocket":
                box(c,RED,14,1,4,4);box(c,RED,11,5,10,4);
                box(c,WHITE,10,9,12,14);box(c,BLUE,13,11,6,6);box(c,CREAM,14,12,2,2);
                box(c,RED,6,19,4,7);box(c,RED,22,19,4,7);
                box(c,GOLD,12,23,8,5);box(c,GOLD,15,28,2,3);break;
            case "helicopter":
                box(c,WHITE,3,4,26,2);box(c,GOLD,14,3,3,9);box(c,RED,6,11,18,11);
                box(c,RED,2,15,7,3);box(c,RED,1,11,3,8);box(c,SEA,16,12,8,6);box(c,RED,23,15,5,7);
                box(c,CREAM,10,22,2,4);box(c,CREAM,21,22,2,4);box(c,GOLD,6,26,22,2);break;
            case "plane":
                box(c,WHITE,14,2,4,27);box(c,WHITE,2,12,28,5);box(c,BLUE,14,8,4,5);
                box(c,RED,9,25,14,3);box(c,GOLD,9,3,14,2);break;
            case "airship":
                box(c,RED,6,5,20,11);box(c,RED,9,2,14,17);box(c,GOLD,12,2,8,19);
                box(c,CREAM,15,2,2,19);box(c,CREAM,11,19,2,6);box(c,CREAM,19,19,2,6);
                box(c,WOOD,10,24,12,6);box(c,GOLD,9,24,14,2);break;
            case "boat":box(c,WOOD,4,21,24,4);box(c,WOOD,8,25,16,3);box(c,GOLD,14,3,3,18);
                for(int i=0;i<4;i++)box(c,WHITE,11-i*2,4+i*4,3+i*2,4);box(c,SEA,2,28,28,3);break;
            case "rail":for(int i=0;i<5;i++)box(c,WOOD,3,3+i*6,26,4);box(c,WHITE,7,2,4,28);box(c,WHITE,21,2,4,28);break;
            case "lift":box(c,SEA,4,2,24,28);box(c,INK,7,6,18,21);box(c,GOLD,14,9,4,15);
                for(int i=0;i<3;i++){box(c,GOLD,14-i*2,9+i*2,4+i*4,2);box(c,GOLD,14-i*2,22-i*2,4+i*4,2);}break;
            case "paint":box(c,RED,9,10,14,20);box(c,GOLD,9,14,14,10);box(c,WHITE,12,5,8,5);box(c,SEA,3,5,6,3);break;
            case "hammer":case "pencil":c.rotate(39,16,16);box(c,WOOD,13,5,6,26);box(c,key.equals("hammer")?WHITE:GOLD,key.equals("hammer")?5:12,4,key.equals("hammer")?22:8,9);break;
            case "bin":box(c,RED,6,10,20,19);box(c,RED,3,5,26,4);box(c,RED,12,2,8,4);box(c,INK,11,13,3,13);box(c,INK,18,13,3,13);break;
            case "stop":box(c,RED,6,4,7,24);box(c,RED,19,4,7,24);break;
            case "die":box(c,CREAM,3,3,26,26);for(int i=0;i<5;i++)box(c,INK,i==4?14:7+i%2*14,i==4?14:7+i/2*14,4,4);break;
            default:box(c,WHITE,3,3,26,26);for(int i=0;i<3;i++){int x=i==1?18:5,y=i==2?18:5;box(c,INK,x,y,9,9);box(c,WHITE,x+3,y+3,3,3);}
                box(c,INK,20,19,6,6);if(key.equals("scan"))box(c,RED,1,14,30,3);
        }
    }
    void scene(Canvas c,int n){
        box(c,0xff85daf2,1,3,30,26);box(c,0xffffea87,22,5,6,6);
        box(c,n==1?BLUE:n==2?GOLD:LEAF,1,18,30,11);
        if(n==3||n==0)for(int i=0;i<6;i++)box(c,i<2?WHITE:0xff708295,13-i*2,5+3*i,4+4*i,3);
        if(n==2){box(c,0xffec993a,1,15,12,5);box(c,SEA,10,23,14,4);}
        if(n==1){box(c,CREAM,7,18,17,4);box(c,SEA,2,25,11,2);box(c,SEA,21,23,9,2);}
        if(n!=3){int x=n==1?14:20;box(c,WOOD,x,13,3,7);box(c,0xff388846,x-4,10,11,5);box(c,0xff53af43,x-2,7,7,4);}
        if(n==0)box(c,SEA,1,24,16,5);
    }
    static final int[] COATS={WHITE,0xffdf9454,0xff479976,0xffb87142,0xff969cac,0xfffa8745,BLUE,LEAF,0xff639b40,GOLD,SEA,WHITE,0xffd69a51,WHITE,0xff89cf45};
    void animal(Canvas c,int n){
        int coat=COATS[n];
        if(n==5){box(c,GOLD,1,11,6,12);box(c,coat,6,10,23,14);box(c,GOLD,12,6,9,5);box(c,WHITE,15,10,4,14);box(c,INK,23,13,3,3);return;}
        if(n==9){box(c,SEA,1,9,30,10);box(c,INK,11,7,10,18);box(c,GOLD,11,17,10,10);box(c,WHITE,13,10,2,3);box(c,WHITE,18,10,2,3);return;}
        if(n==8){box(c,LEAF,3,22,6,5);box(c,LEAF,16,22,6,5);box(c,coat,2,11,21,12);box(c,0xff49804c,6,7,13,8);box(c,LEAF,21,14,10,8);box(c,INK,26,15,2,3);return;}
        if(n==14){box(c,coat,1,16,11,4);box(c,coat,1,19,3,7);box(c,coat,3,23,5,4);box(c,coat,7,21,3,5);}
        if(n==1){box(c,coat,6,1,6,14);box(c,coat,20,1,6,14);box(c,0xffffc5b7,8,2,2,8);box(c,0xffffc5b7,22,2,2,8);}
        if(n==4||n==13||n==11||n==12)for(int i=0;i<3;i++){box(c,coat,5,4+i*2,3+i*2,3);box(c,coat,24-i*2,4+i*2,3+i*2,3);}
        if(n==3||n==0){box(c,WOOD,1,10,6,10);box(c,WOOD,25,10,6,10);}
        if(n==11){box(c,GOLD,14,1,4,10);box(c,0xffd58cff,19,7,5,6);}
        if(n==6)box(c,SEA,10,4,9,7);
        boolean frog=n==7||n==10||n==14;
        box(c,coat,n==14?9:5,10,n==14?20:22,17);
        if(n==0)box(c,0xffbc8e65,8,14,16,12);
        if(n==13)box(c,0xffb5ccde,7,11,18,5);
        for(int i=0;i<2;i++){int x=9+i*11;if(frog)box(c,n==14?GOLD:coat,x-2,6,8,8);box(c,INK,x,frog?9:15,3,4);}
        if(n==2||n==6)box(c,GOLD,7,20,18,6);
        else if(frog)box(c,INK,13,21,10,2);
        else{box(c,n==11?0xffffa7be:CREAM,10,20,12,7);box(c,INK,14,20,4,3);}
    }
}
