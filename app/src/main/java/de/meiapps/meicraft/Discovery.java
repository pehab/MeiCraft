package de.meiapps.meicraft;

/** Stable bit numbers for the device's notebooks. Never seed entries from inventory. */
final class Discovery {
    static final int ANIMALS=0,MATERIALS=5,RECIPES=28,EXTRA=36,GARDEN=EXTRA+Habitats.NAMES.length,HOME=GARDEN+Garden.NAMES.length,END=HOME+3;
    static final int[] FIRST={ANIMALS,MATERIALS,RECIPES,EXTRA,GARDEN,HOME,END};
    static final String[] GROUP={"Tiere","Materialien","Geheimrezepte","Wildtiere","Garten","Wohnen"};
    static final String[] ANIMAL={"Schaf","Hase","Ente","Hund","Katze"};
    static final String[] CLUES={
        "Auf der Wiese wächst ein weiches Fell.","Wer hüpft mit langen Ohren durchs Gras?",
        "Am Wasser hörst du ein Quaken.","Ein seltener Freund auf der Wiese wedelt mit dem Schwanz.",
        "Auf der Wiese versteckt sich jemand, der schnurrt.",
        "Oben grün, unten braun.","Schau direkt unter das Gras.","Suche unter der Erde.",
        "Schau am Strand nach.","Woraus besteht ein Baumstamm?","Schau in die Baumkronen.",
        "Verbinde Erde und Stein an der Werkbank.","Schmilz ein Stück Strand.","Verarbeite einen Baumstamm.",
        "Hier schwimmen Enten.","Dieser Stein erhellt dunkle Räume.","Auf hohen Bergen wird es kalt.",
        "Suche nach braunen Flecken im Fels.","Baue ihn an der Werkbank aus Eisen.",
        "Eine heiße, orange Flüssigkeit.","Heißes Erz verändert sich.","Dunkle Flecken im Fels verraten es.",
        "Verkohle einen Holzblock.","Wasser kühlt etwas Glühendes ab.","Es funkelt unter der Erde.",
        "Damit treibst du Schiffe, Autos und Fluggeräte an.","Ein funkelndes Fenster.","Ein dunkler Stein bekommt eine glatte Oberfläche."
    };
    static final int[] FROM={4,15,5,18,19,8,13,14};
    static final int[] TO={8,19,18,21,23,22,16,11};
    static final String[] RIDDLE={
        "Was passiert mit Sand neben etwas sehr Heißem?",
        "Lass zwei verschiedene Flüssigkeiten aufeinandertreffen.",
        "Leg einen Stamm über die Hitze. Halte Wasser fern.",
        "Gib schwarzer Kohle von unten ordentlich Hitze.",
        "Welches Metall macht dunklen Vulkanstein glatt?",
        "Bring einen funkelnden Stein ans Fenster.",
        "Erhitze Erz von unten. Geduld lohnt sich.",
        "Sechs heiße Felder. Zwei gleiche Metallblöcke in der Mitte. Schau nach Spuren in alten Ruinen."
    };
    static final String[] HOW={
        "Setze Sand direkt neben Lava. Warte, bis er zu Glas wird.",
        "Bringe Wasser an Lava. Die Lava kühlt zu Basalt ab.",
        "Setze Holz direkt über Lava und halte Wasser fern. Das Holz wird zu Kohle.",
        "Baue die Kohle ab und setze sie direkt über Lava. Halte Wasser fern.",
        "Lege einen Eisenblock direkt neben Basalt.",
        "Lege einen Kristall neben Glas. Der Kristall geht im Glas auf.",
        "Setze Eisenerz direkt über eine Lavaquelle und warte.",
        "Baue auf sechs Lavaquellen ein Rechteck aus zwei Spalten und drei Reihen.\n\nStein     Glas\nEisen     Eisen\nGlas       Stein\n\nNimm zwei Eisenblöcke. Die sechs Baublöcke werden zu einem Leuchtstein."
    };
    static final int[] ROOM={Furniture.CHAIR,Furniture.LAMP,Furniture.CHEST};
    static final String[] ROOM_HINTS={"Schau auf den Boden eines Stuhls.","Schau auf den Boden einer eingeschalteten Lampe.","Schau auf den Boden einer gefüllten Truhe."};
    static int furnishing(Furniture.Item p){
        if(p==null)return -1;
        if(p.kind==Furniture.CHAIR)return HOME;
        if(p.kind==Furniture.LAMP&&p.on)return HOME+1;
        if(p.kind==Furniture.CHEST&&p.total()>0)return HOME+2;
        return -1;
    }
    static String title(int i){
        if(i>=HOME)return Furniture.NAMES[ROOM[i-HOME]];
        if(i>=GARDEN)return Garden.NAMES[i-GARDEN];
        if(i>=EXTRA)return Habitats.NAMES[i-EXTRA];
        return i<MATERIALS?ANIMAL[i]:i<RECIPES?World.NAMES[i-MATERIALS+1]:World.NAMES[TO[i-RECIPES]];
    }
    static String hint(int i){return i>=HOME?ROOM_HINTS[i-HOME]:i>=GARDEN?Garden.tip(i-GARDEN):i>=EXTRA?Habitats.HINTS[i-EXTRA]:i<RECIPES?CLUES[i]:RIDDLE[i-RECIPES];}
    static long bit(int i){return 1L<<i;}
    static long range(int start,int end){return bit(end)-bit(start);}
    static int count(long bits,int group){return Long.bitCount(bits&range(FIRST[group],FIRST[group+1]));}
    static final String[] MEDALS={"Erste Spur","Tierfreund","Spürnase","Steinsammler","Tüftler","Meisterentdecker","Regenbogenfreund","Weltenbummler"};
    static final String[] GOALS={"Mach deine erste Entdeckung.","Finde alle fünf Tierarten.","Finde Hund und Katze.",
        "Finde alle 23 Materialien.","Beobachte drei Geheimrezepte.","Fülle die ersten drei Kapitel.","Entdecke das Einhorn.","Finde alle Wildtiere in verschiedenen Welten."};
    static boolean won(long bits,int n){
        switch(n){
            case 0:return bits!=0;
            case 1:return count(bits,0)==5;
            case 2:return (bits&24)==24;
            case 3:return count(bits,1)==23;
            case 4:return count(bits,2)>=3;
            case 5:return (bits&range(0,EXTRA))==range(0,EXTRA);
            case 6:return (bits&bit(Habitats.entry(Habitats.UNICORN)))!=0;
            default:return count(bits,3)==Habitats.NAMES.length;
        }
    }
    long pending;
    int focus=-1;
    float elapsed;
    void look(int item,float dt){
        if(focus!=item){focus=item;elapsed=0;}
        if(item>=0&&(item<RECIPES||item>=EXTRA&&item<END)&&(elapsed+=Math.min(.1f,dt))>=.5f)pending|=bit(item);
    }
    void reaction(World w,int x,int y,int z,int before,int after){
        if(before==after||before==0||after==0)return;
        float dx=x+.5f-w.x,dy=y+.5f-w.y,dz=z+.5f-w.z;
        if(dx*dx+dy*dy+dz*dz>100)return;
        for(int i=0;i<TO.length;i++)if(before==FROM[i]&&after==TO[i]){
            pending|=bit(RECIPES+i)|bit(MATERIALS+after-1);
            return;
        }
    }
    long take(){long bits=pending;pending=0;return bits;}
}
