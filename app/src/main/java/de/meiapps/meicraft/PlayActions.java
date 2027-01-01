package de.meiapps.meicraft;

/** One decision for both the yellow HUD button and its tap handler. */
enum PlayActions {
    NONE(""), PET("Tier"), HELM("Steuern"), ROCKET("Rakete"), RELEASE("Loslassen"),
    BOAT("Boot starten"), LAND("Aussteigen"), BOARD("Einsteigen"), EXIT("Aussteigen"),
    POINTS("Weiche stellen"), SWITCH("Schalten"), CALL("Aufzug rufen"),
    FLOOR("Etage wählen"), MOTOR("Motor"), START("Starten"), STOP("Anhalten"),
    MECHANISM("Weiter"), MACHINE("Weiter"), END_TOOL("Fertig");

    final String label;
    PlayActions(String label){this.label=label;}
    static PlayActions choose(GameView g,World w,int[] hit){
        if(w.boat.active)return LAND;
        if(w.tracks.ride.active())return EXIT;
        if(g.helm.driving>=0)return RELEASE;
        if(g.drives.editing())return MACHINE;
        if(g.mechanics.stage>0)return MECHANISM;
        if(g.art.spraying||g.rail.tool>=0)return END_TOOL;
        if(hit!=null){
            Machines.Rig button=w.machines.button(hit[0],hit[1],hit[2]);
            if(button!=null)return button.lift()?CALL:button.running?STOP:START;
            if(w.mechanics.at(w,hit[0],hit[1],hit[2])!=null)return SWITCH;
        }
        Ships.Hull ship=w.ships.aboard(w);
        if(ship!=null&&ship.rocket!=null)return ship.flight?NONE:ROCKET;
        if(ship!=null&&ship.nearHelm(w))return HELM;
        if(w.wildlife.target(w)!=null)return PET;
        Tracks.Node node=g.rail.target(w,hit);
        if(node!=null&&node.kind==Tracks.SWITCH)return POINTS;
        if(node!=null&&node.kind==Tracks.STATION)return BOARD;
        Machines.Rig ride=w.machines.riding(w);
        if(ride!=null)return ride.lift()?FLOOR:MOTOR;
        if(ship==null&&hit!=null&&w.get(hit[0],hit[1],hit[2])==10)return BOAT;
        return NONE;
    }
    void run(GameView g){
        switch(this){
            case LAND:case BOAT:g.boatAction();break;
            case BOARD:case EXIT:case POINTS:g.rail.use();break;
            case ROCKET:case HELM:case RELEASE:g.helm.use();break;
            case SWITCH:case MECHANISM:g.mechanics.use();break;
            case END_TOOL:g.rail.tool=-1;g.art.spraying=false;g.message("Wieder im Baumodus");break;
            case PET:g.petAnimal();break;
            case CALL:case FLOOR:case MOTOR:case START:case STOP:case MACHINE:g.drives.use();break;
            case NONE:break;
        }
    }
}
