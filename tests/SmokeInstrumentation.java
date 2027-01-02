package de.meiapps.meicraft;

import android.app.*;
import android.content.*;
import android.os.*;
import android.opengl.GLES20;
import java.io.*;
import java.util.concurrent.*;

public final class SmokeInstrumentation extends Instrumentation {
 int checks;String phase;
 void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
 void tap(GameView game,float x,float y){
  float[] point=new float[2];runOnMainSync(()->{game.hud.layoutHud();int[] location=new int[2];game.hud.getLocationOnScreen(location);point[0]=location[0]+game.hud.offsetX+x*game.hud.scale;point[1]=location[1]+game.hud.offsetY+y*game.hud.scale;});
  long now=SystemClock.uptimeMillis();android.view.MotionEvent down=android.view.MotionEvent.obtain(now,now,0,point[0],point[1],0);sendPointerSync(down);down.recycle();android.view.MotionEvent up=android.view.MotionEvent.obtain(now,now+30,1,point[0],point[1],0);sendPointerSync(up);up.recycle();waitForIdleSync();
 }

 void stickEvent(GameView game,int action,int[] ids,float[][] positions){
  runOnMainSync(()->{
   game.hud.layoutHud();android.view.MotionEvent.PointerProperties[] properties=new android.view.MotionEvent.PointerProperties[ids.length];android.view.MotionEvent.PointerCoords[] coordinates=new android.view.MotionEvent.PointerCoords[ids.length];
   for(int i=0;i<ids.length;i++){properties[i]=new android.view.MotionEvent.PointerProperties();properties[i].id=ids[i];properties[i].toolType=android.view.MotionEvent.TOOL_TYPE_FINGER;coordinates[i]=new android.view.MotionEvent.PointerCoords();coordinates[i].x=game.hud.offsetX+positions[i][0]*game.hud.scale;coordinates[i].y=game.hud.offsetY+positions[i][1]*game.hud.scale;coordinates[i].pressure=1;coordinates[i].size=1;}
   long now=SystemClock.uptimeMillis();android.view.MotionEvent event=android.view.MotionEvent.obtain(now,now,action,ids.length,properties,coordinates,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);game.hud.dispatchTouchEvent(event);event.recycle();
  });
 }
 void testSwipeControl(MainActivity activity,GameView game)throws Exception{
  float lx=game.hud.joyX,ly=game.hud.joyY,rx=game.hud.designW*.65f,ry=game.hud.designH*.4f;
  runOnMainSync(()->{activity.paused=false;synchronized(game.world){game.world.pitch=0;}});
  stickEvent(game,0,new int[]{31},new float[][]{{lx,ly-40}});
  stickEvent(game,5|(1<<8),new int[]{31,17},new float[][]{{lx,ly-40},{rx,ry}});
  stickEvent(game,2,new int[]{31,17},new float[][]{{lx,ly-40},{rx+30,ry+120}});
  Thread.sleep(250);check(game.forward>.5f,"movement joystick stays active while swiping");synchronized(game.world){check(game.world.pitch<-.3f,"original swipe control looks down");}
  stickEvent(game,6|(1<<8),new int[]{31,17},new float[][]{{lx,ly-40},{rx+30,ry+120}});check(game.lookId==-1&&game.forward>.5f,"releasing swipe leaves movement active");
  stickEvent(game,3,new int[]{31},new float[][]{{lx,ly-40}});check(game.forward==0&&game.strafe==0&&!game.mineHeld,"cancel clears original controls");
 }
 void clickText(String text)throws Exception{
  for(int attempt=0;attempt<40;attempt++){
   android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
   java.util.List<android.view.accessibility.AccessibilityNodeInfo> matches=root==null?java.util.Collections.emptyList():root.findAccessibilityNodeInfosByText(text);
   matches.sort(java.util.Comparator.comparingInt(node->text.equalsIgnoreCase(node.getText()==null?"":node.getText().toString())?0:1));
   for(android.view.accessibility.AccessibilityNodeInfo node:matches){
    android.graphics.Rect bounds=new android.graphics.Rect();node.getBoundsInScreen(bounds);if(!node.isVisibleToUser()||bounds.isEmpty())continue;
    // A text label may report ACTION_CLICK without invoking its containing tile.
    // Prefer the actual clickable node; list rows retain the coordinate fallback below.
    android.view.accessibility.AccessibilityNodeInfo target=node;
    while(target!=null&&!target.isClickable()){
     android.view.accessibility.AccessibilityNodeInfo parent=target.getParent();if(parent==null||String.valueOf(parent.getClassName()).contains("ListView"))break;target=parent;
    }
    if(target!=null&&target.isClickable()&&target.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)){waitForIdleSync();return;}
    boolean actionable=node.isClickable();
    for(android.view.accessibility.AccessibilityNodeInfo parent=node.getParent();parent!=null&&!actionable;parent=parent.getParent()){
     String kind=String.valueOf(parent.getClassName());actionable=parent.isClickable()||kind.contains("ListView");
    }
    if(!actionable)continue; // Explanatory home labels are not substitutes for a pending dialog row.
    long now=SystemClock.uptimeMillis();android.view.MotionEvent down=android.view.MotionEvent.obtain(now,now,0,bounds.centerX(),bounds.centerY(),0);sendPointerSync(down);down.recycle();android.view.MotionEvent up=android.view.MotionEvent.obtain(now,now+30,1,bounds.centerX(),bounds.centerY(),0);sendPointerSync(up);up.recycle();waitForIdleSync();return;
   }
   if(attempt%4==3)scrollForward(root);Thread.sleep(100);
  }
  throw new AssertionError("UI text not found: "+text);
 }
 boolean scrollForward(android.view.accessibility.AccessibilityNodeInfo node){
  if(node==null)return false;
  if(node.isScrollable()&&node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))return true;
  for(int i=0;i<node.getChildCount();i++)if(scrollForward(node.getChild(i)))return true;return false;
 }
 void awaitSlot(MainActivity activity,int slot)throws Exception{for(int n=0;n<100&&(activity.slot!=slot||activity.world.story!=(slot==1)||activity.paused);n++)Thread.sleep(50);check(activity.slot==slot&&activity.world.story==(slot==1)&&!activity.paused,"selected world slot is active "+slot);}
 void testMechanicsEditor(MainActivity activity,GameView game)throws Exception{
  phase="mechanics editor";World w=game.world;MechanicsController editor=game.mechanics;boolean paused=activity.paused;float yaw=w.yaw,pitch=w.pitch;
  Mechanics.Link link=new Mechanics.Link(new Mechanics.Block(30,35,30,14),java.util.List.of(new Mechanics.Block(31,35,30,7),new Mechanics.Block(32,35,30,7)),0,1,false,"UiTesttor");
  int key=w.idx(30,35,30);Mechanics.Link previous;
  synchronized(w){previous=w.mechanics.links.put(key,link);}
  try{
   runOnMainSync(()->{editor.cancel();editor.editing=w;editor.stage=2;editor.button=link.button;editor.blocks.addAll(link.blocks);editor.draftName=link.name;editor.saving=true;editor.completed(w,editor.draftVersion,new java.io.IOException("fixture save failure"));});
   check(editor.stage==2&&!editor.saving&&editor.blocks.size()==2,"failed online setup preserves the selected switch and group");clickText("Auswahl behalten");check(editor.stage==2&&editor.blocks.size()==2,"keeping a failed draft returns to the same selection");
   runOnMainSync(()->{editor.cancel();editor.removeMenu();});clickText("UiTesttor");clickText("In der Welt markieren");onGl(game,()->{});
   check(editor.highlights.size()==3&&editor.highlightUntil>System.currentTimeMillis(),"management selection marks the named switch and its two blocks");
   check(Math.abs(w.yaw-yaw)>.001f||Math.abs(w.pitch-pitch)>.001f,"showing a mechanism aims the camera toward its switch without teleporting");
  }finally{runOnMainSync(()->{editor.cancel();activity.paused=paused;});onGl(game,()->{synchronized(w){if(previous==null)w.mechanics.links.remove(key);else w.mechanics.links.put(key,previous);w.yaw=yaw;w.pitch=pitch;}});}
 }
 void testPlayMode(MainActivity activity,GameView game)throws Exception{
  phase="look-only play mode";World original=game.world;boolean oldMode=game.lookOnly,oldHints=game.showPlayerHints,oldPaused=activity.paused;World fixture=World.emptyOnlineTile(321);fixture.online=false;fixture.progress.onlineTools=false;fixture.story=true;fixture.progress.chapter=7;fixture.progress.inventory[2]=10;fixture.x=48.5f;fixture.y=34.6f;fixture.z=48.5f;fixture.yaw=0;fixture.pitch=0;fixture.set(48,34,46,14);fixture.set(51,34,46,7);
  Mechanics.Link link=new Mechanics.Link(new Mechanics.Block(48,34,46,14),java.util.List.of(new Mechanics.Block(51,34,46,7)),0,1,false,"Verstecktür");fixture.mechanics.install(fixture,link);
  try{runOnMainSync(()->{activity.paused=true;game.playMode();});clickText("Umschauen ·");check(game.lookOnly&&activity.getSharedPreferences("play-settings",0).getBoolean("lookOnly",false),"look-only mode can be selected and persists on the device");
   runOnMainSync(game::visibilitySettings);clickText("Ausblenden · Versteckspielen");check(!game.showPlayerHints&&game.lookOnly&&!activity.getSharedPreferences("play-settings",0).getBoolean("showPlayerHints",true),"visibility settings persist independently of the active play mode");
   runOnMainSync(()->activity.paused=true);onGl(game,()->{activity.world=fixture;game.replace(fixture);});byte[] blocks=fixture.blocks.clone();int[] inventory=fixture.progress.inventory.clone();game.edit(false);game.edit(true);onGl(game,()->{game.mineHeld=true;game.mining(10);});check(java.util.Arrays.equals(blocks,fixture.blocks)&&java.util.Arrays.equals(inventory,fixture.progress.inventory),"look-only blocks held mining and placement without consuming inventory");
   onGl(game,()->game.mechanics.activate(fixture,link));check(fixture.get(52,34,46)==7&&fixture.get(51,34,46)==0,"manual hidden door remains usable while look-only is active");
   onGl(game,()->{game.mechanics.activate(fixture,link.toggle());fixture.mechanics.links.put(fixture.idx(48,34,46),link.mode(true));fixture.x=48.5f;fixture.y=36.6f;fixture.z=46.5f;game.mechanics.nextPlateScan=0;game.mechanics.plateRetry.clear();game.mechanics.tick(fixture,.25f);});check(fixture.get(52,34,46)==7,"pressure plates remain active in look-only mode");
   onGl(game,()->{fixture.x=60;fixture.y=40;fixture.z=60;fixture.set(51,34,46,3);game.mechanics.nextPlateScan=0;game.mechanics.plateRetry.clear();game.mechanics.tick(fixture,.25f);});check(fixture.get(52,34,46)==7&&fixture.get(51,34,46)==3,"blocked return does not overwrite a structure");
   onGl(game,()->{fixture.set(51,34,46,0);game.mechanics.nextPlateScan=0;game.mechanics.plateRetry.clear();game.mechanics.tick(fixture,.25f);});check(fixture.get(51,34,46)==7&&fixture.get(52,34,46)==0,"pressure door returns after its blocked path becomes free");
  }finally{runOnMainSync(()->{game.setLookOnly(oldMode);game.setPlayerHints(oldHints);activity.paused=true;});onGl(game,()->{activity.world=original;game.replace(original);game.mechanics.plateRetry.clear();});runOnMainSync(()->activity.paused=oldPaused);}
 }
 void testDrives(MainActivity activity,GameView game)throws Exception{
  phase="moving platforms";World original=game.world,w=World.emptyOnlineTile(777);
  w.online=false;w.story=false;w.flying=false;
  boolean paused=activity.paused,look=game.lookOnly;
  try{
   runOnMainSync(()->activity.paused=true);
   onGl(game,()->{
    activity.world=w;game.replace(w);game.lookOnly=false;
    MachineControls controls=game.drives;
    w.x=48.5f;w.z=48.5f;w.y=22.61f;
    for(int x=47;x<=49;x++)for(int z=47;z<=49;z++)w.set(x,20,z,9);
    w.set(46,21,48,14);w.set(46,27,48,14);
    controls.begin(0);
    for(int[] hit:new int[][]{{47,20,47},{49,20,49},{46,21,48},{46,27,48}})controls.capture(w,hit,true);
    controls.finish();Machines.Rig lift=w.machines.riding(w);
    check(lift!=null&&lift.parts.length==9,"select platform corners and two buttons");
    controls.change(lift,1,2,true);
    for(int i=0;i<45;i++)game.tick(.05f);
    check(Math.abs(w.y-28.61f)<.1f,"player rides to upper stop under gravity");
    w.yaw=(float)Math.PI/2;w.pitch=-.5f;
    check(w.ray(6)!=null&&w.ray(6)[0]==46,"looking at upper call button");
    check(game.hud.liftTouch(game.hud.mineX,game.hud.actionY-68),"use down inside cabin");
    game.hud.liftTouch(game.hud.placeX,game.hud.actionY-68);
    for(int i=0;i<45;i++)game.tick(.05f);
    check(Math.abs(w.y-22.61f)<.1f,"return without aiming and ignore input during travel");
    check(game.hud.liftTouch(game.hud.placeX,game.hud.actionY-68),"use up inside cabin");
    for(int i=0;i<45;i++)game.tick(.05f);
    check(Math.abs(w.y-28.61f)<.1f,"ride back up");
    controls.begin(Machines.Y);
    for(int[] hit:new int[][]{{48,27,42},{49,27,42},{50,27,42}}){
     w.set(hit[0],hit[1],hit[2],7);controls.capture(w,hit,true);
    }
    controls.choosingSwitch=true;w.set(44,27,42,14);controls.capture(w,new int[]{44,27,42},true);
    controls.finish();Machines.Rig motor=w.machines.button(44,27,42);
    check(motor!=null&&!motor.lift(),"configure motor");controls.change(motor,0,2,true);
    for(int i=0;i<20;i++)game.tick(.05f);
    check(w.machines.button(44,27,42).pose>.5f,"motor turns on the game clock");
    controls.begin(Machines.Z);
    for(int[] hit:new int[][]{{40,27,32},{40,24,32}}){
     w.set(hit[0],hit[1],hit[2],7);controls.capture(w,hit,true);
    }
    controls.choosingSwitch=true;w.set(35,27,32,14);controls.capture(w,new int[]{35,27,32},true);
    controls.finish();controls.retrofit(w.machines.button(35,27,32),4);
    Machines.Rig wheel=w.machines.button(35,27,32);
    check(wheel.cabins!=null,"retrofit upright wheel");
    w.x=wheel.cabins.x[0];w.y=wheel.cabins.y[0]+1.61f;w.z=wheel.cabins.z[0];game.resetMotion();
    controls.change(wheel,0,2,true);
    for(int i=0;i<140;i++)game.tick(.05f);
    check(w.y>24&&w.machines.riding(w)!=null,"ride a level cabin with gravity active");
   });
   onGlAfterFrame(game,()->checkGl("lift and motor rendering"));
   phase="roller coaster";
   onGl(game,()->{
    for(int x=12;x<48;x++)for(int z=24;z<48;z++)w.set(x,18,z,x<24?10:1);
    w.x=23;w.y=21;w.z=26;w.wildlife.tick(w,1234);
    check(w.wildlife.nearby.size()>=2,"sparse wildlife");
    w.pets.install(w,new Pets.Pet(Pets.id(26,26),Wildlife.DOG,1,"Balu",Pets.WAIT,26,18,26));
    w.pets.install(w,new Pets.Pet(Pets.id(38,26),Wildlife.CAT,1,"Mimi",Pets.WAIT,27,18,26));
    w.x=26.5f;w.z=29.5f;w.y=20.6f;w.yaw=0;w.pitch=-.37f;w.wildlife.tick(w,1250);
    check(PlayActions.choose(game,w,w.ray(6))==PlayActions.PET,"pet action on dog");
   });
   onGlAfterFrame(game,()->checkGl("wildlife rendering"));
   phase="wooden boat";
   onGl(game,()->{
    w.x=17.5f;w.y=21;w.z=33.5f;w.pitch=-1.4f;w.yaw=0;
    check(game.boatAction()&&w.boat.active,"board from water target");
    check(PlayActions.choose(game,w,null)==PlayActions.LAND,"always allow leaving boat");
    game.forward=1;
    for(int i=0;i<20;i++)game.tick(.05f);
    check(w.z<32&&w.boat.active,"sail with joystick");
   });
   onGlAfterFrame(game,()->checkGl("wooden hull"));
   phase="lava drive";
   onGl(game,()->{
    w.boat.shift(w,4);game.tick(.05f);
    check(w.boat.power==4&&w.boat.speed>5,"creative motor");
    OnlineSession.Player peer=new OnlineSession.Player("peer","Mia\u2064\ufe02",0,17,21,30,0,0,0);
    check(peer.sailing&&peer.engine==4&&peer.name.equals("Mia")&&peer.color==WorldArt.COLORS[2],"remote ship and name color");
   });
   onGlAfterFrame(game,()->checkGl("lava drive rendering"));
   onGl(game,()->{
    check(game.boatAction()&&!w.boat.active,"leave boat");
   });
   phase="custom ship";
   onGl(game,()->{
    for(int a=16;a<=18;a++)for(int c=29;c<=31;c++)w.set(a,19,c,9);
    Ships.Hull hull=Ships.scan(w,17,19,30);
    game.helm.save(w,null,hull);
    w.x=17.5f;w.z=30.5f;w.y=21.61f;w.yaw=0;w.pitch=-.8f;
    check(PlayActions.choose(game,w,w.ray(6))==PlayActions.HELM,"show steering action");
    PlayActions.HELM.run(game);
    check(game.helm.driving==hull.helm&&PlayActions.choose(game,w,null)==PlayActions.RELEASE,"take helm");
    game.forward=1;
    for(int i=0;i<15;i++)game.tick(.05f);
    check(w.z<29.5f&&w.ships.aboard(w)!=null,"ride custom deck");
    game.strafe=1;
    for(int i=0;i<8;i++)game.tick(.05f);
    // GameView normalizes simultaneous full forward and right input to a unit vector.
    float expectedTurn=(float)(-1.65*8*.05/Math.sqrt(2));
    Ships.Hull turning=w.ships.aboard(w);
    check(turning!=null&&Math.abs(turning.yaw-expectedTurn)<.001f&&w.x>17.55f,"turn custom deck with stick");
    check(Math.abs(w.yaw-expectedTurn)<.001f&&Math.abs(turning.px(Ships.key(17,19,29))-w.x+Math.sin(expectedTurn))<.001,"bow and camera turn together");
    check(game.helm.use()&&game.helm.driving<0,"release helm");
    for(int i=0;i<15;i++)game.tick(.05f);
    check(w.ships.aboard(w)!=null,"keep passenger on deck");
   });
   onGlAfterFrame(game,()->checkGl("block ship and helm"));
   onGl(game,()->{
    game.resetMotion();
   });
   onGl(game,()->{
    for(int x=20;x<=32;x++){
     w.set(x,18,20,3);
     game.rail.tool=x==20||x==32?Tracks.STATION:x<24?Tracks.POWER:x>28?Tracks.BRAKE:Tracks.RAIL;
     game.rail.edit(w,new int[]{x,18,20},true);
    }
    w.x=20.5f;w.y=20.61f;w.z=23.5f;w.yaw=3.14f;w.pitch=0;
    check(PlayActions.choose(game,w,null)==PlayActions.END_TOOL,"track tool can finish");
    PlayActions.END_TOOL.run(game);
    check(PlayActions.choose(game,w,w.ray(6))==PlayActions.BOARD,"show station three blocks away");
    PlayActions.BOARD.run(game);
    check(w.tracks.ride.active()&&PlayActions.choose(game,w,null)==PlayActions.EXIT,"board three blocks away facing away from station");
    game.turnX=250;game.turnY=-100;
    game.tick(.05f);
    check(w.tracks.ride.active()&&w.x>20.5f,"board and depart");
    check(Math.abs(w.yaw-w.tracks.ride.heading+1)<.01f&&w.pitch>.2f,"pan and tilt independently");
   });
   onGlAfterFrame(game,()->checkGl("rails and cart"));
   onGl(game,()->{
    for(int i=0;i<100&&w.tracks.ride.active();i++)game.tick(.05f);
    check(!w.tracks.ride.active()&&Math.abs(w.x-32.5f)<.01f,"stop at destination");
    w.set(45,24,20,3);w.yaw=-(float)Math.PI/2;w.x=41;w.y=27;w.z=20;
    game.rail.tool=Tracks.LOOP12;
    game.rail.edit(w,new int[]{45,24,20},true);
    check(game.rail.pending()&&game.rail.allowed&&w.tracks.get(w,45,24,20)==null,"loop preview before build");
   });
   onGlAfterFrame(game,()->checkGl("loop preview"));
   onGl(game,()->{
    game.rail.edit(w,null,false);
    check(!game.rail.pending()&&w.tracks.get(w,45,24,20)==null,"cancel loop");
    game.rail.edit(w,new int[]{45,24,20},true);game.rail.edit(w,null,true);
    Tracks.Node loop=w.tracks.get(w,45,24,20);
    check(loop!=null&&loop.kind==Tracks.LOOP12&&loop.choice==0,"build loop along X");
    check(!game.rail.pending()&&game.rail.tool==Tracks.RAIL,"continue with normal rail after loop");
    game.rail.tool=Tracks.DROP;
    w.set(65,24,20,3);w.set(65,25,20,3);
    game.rail.edit(w,new int[]{65,24,20},true);game.rail.edit(w,null,true);
    check(game.rail.pending()&&!game.rail.allowed&&game.rail.hint(Tracks.DROP).contains("Drei"),"blocked drop keeps reason");
    w.set(65,25,20,0);game.rail.edit(w,null,true);
    check(w.tracks.get(w,65,24,20).kind==Tracks.DROP&&!game.rail.pending(),"retry drop");
    game.rail.tool=-1;
   });
   onGlAfterFrame(game,()->checkGl("loop rails"));
   phase="retake airborne helm";
   onGl(game,()->{
    w.set(50,27,54,9);w.set(51,27,54,Materials.EMBER);w.set(51,28,54,Materials.CRYSTAL);
    Ships.Hull ship=Ships.scan(w,50,27,54,false,true);
    game.helm.save(w,null,ship);
    w.x=50.5f;w.z=54.5f;w.y=29.61f;w.pitch=0;w.yaw=0;
    PlayActions.HELM.run(game);
    game.vertical=1;game.forward=1;
    for(int i=0;i<20;i++)game.tick(.05f);
    game.vertical=game.forward=0;
    PlayActions.RELEASE.run(game);
    check(w.y>32&&w.z<53&&game.helm.driving<0,"airship moved before release");
    PlayActions action=PlayActions.choose(game,w,null);
    check(action==PlayActions.HELM,"show steering button at current altitude");
    action.run(game);
    check(game.helm.driving==ship.helm,"retake airborne helm");
    PlayActions.RELEASE.run(game);
   });
   phase="helicopter and rotor";
   onGl(game,()->{
    for(int x=59;x<=61;x++)for(int z=59;z<=61;z++){
     w.set(x,26,z,3);if(x!=60)w.set(x,27,z,Materials.COAL);w.set(x,28,z,9);
    }
    w.set(60,28,61,Materials.EMBER);w.set(60,29,61,9);w.set(60,30,61,9);w.set(60,31,61,14);
    Ships.Hull heli=Ships.scan(w,60,28,60,false,true,true);
    game.helm.save(w,null,heli);
    w.x=60.5f;w.z=60.5f;w.y=30.61f;w.pitch=0;w.yaw=0;
    check(game.helm.use()&&game.helm.flying(w),"pilot has vertical controls");
    game.vertical=1;game.tick(.05f);game.vertical=0;
    check(w.y>30.7f,"pilot rises with helicopter");
    game.helm.use();w.z=69;w.y=33;w.pitch=-.25f;
   });
   onGlAfterFrame(game,()->checkGl("helicopter rotor rendering"));
   phase="rocket launch and return";
   onGl(game,()->{
    for(int x=69;x<=71;x++)for(int z=69;z<=71;z++){
     w.set(x,24,z,7);if(x!=70&&z!=70)w.set(x,25,z,Materials.COAL);w.set(x,26,z,9);
    }
    w.set(70,26,71,Materials.EMBER);w.set(70,27,71,8);w.set(70,28,71,8);w.set(70,29,71,14);
    Ships.Hull rocket=Ships.scan(w,70,26,70,false,true,false,true);
    game.helm.save(w,null,rocket);
    w.x=70.5f;w.z=70.5f;w.y=28.61f;w.pitch=0;w.yaw=0;
    check(PlayActions.choose(game,w,null)==PlayActions.ROCKET,"yellow rocket action");
   });
   runOnMainSync(()->PlayActions.ROCKET.run(game));
   clickText("Anzug anziehen");clickText("Testflug");
   runOnMainSync(()->activity.paused=true);
   onGl(game,()->{
    Ships.Hull h=w.ships.aboard(w);
    check(h!=null&&h.until>game.art.now()&&game.helm.suited,"launch registered");
    h.until=game.art.now()+6000;game.tick(.05f);
    check(game.helm.exterior==h&&game.helm.onFlight&&w.y>40&&game.helm.line.contains("Aussicht"),"test flight carries local player");
   });
   onGlAfterFrame(game,()->checkGl("rocket flight"));
   onGl(game,()->{
    w.ships.aboard(w).until=game.art.now()-1;game.tick(.05f);
    check(game.helm.exterior==null&&!game.helm.onFlight&&Math.abs(w.y-28.61f)<.05f,"automatic return");
   });
  }finally{
   onGl(game,()->{activity.world=original;game.replace(original);game.lookOnly=look;});
   runOnMainSync(()->activity.paused=paused);
  }
 }
 void testArt(MainActivity activity,GameView game)throws Exception{
  phase="graffiti and portal rendering";
  World original=game.world,w=World.emptyOnlineTile(777);w.online=false;w.story=false;
  boolean paused=activity.paused;String previous=game.art.name;
  try{
   runOnMainSync(()->activity.paused=true);
   onGl(game,()->{
    activity.world=w;game.replace(w);w.x=48.5f;w.z=46.5f;w.y=38.61f;w.yaw=0;w.pitch=0;
    for(int center:new int[]{48,60}){
     for(int i=-2;i<=2;i++)for(int j=0;j<=4;j++)
      if(Math.abs(i)==2||j==0||j==4)w.set(center+i,40-j,40,i==0&&j==0?20:18);
     check(game.art.water(w,center,37,40),"one water placement fills the opening");
    }
    for(int i=-2;i<=2;i++)for(int j=-2;j<=2;j++)
     if(Math.max(Math.abs(i),Math.abs(j))==2)w.set(48+i,35,45+j,i==2&&j==0?19:18);
    check(game.art.water(w,49,35,45),"horizontal frame accepts water");
    w.set(45,38,40,9);game.art.name="Mia";
    game.art.paint(w,new int[]{45,38,40,45,38,41},true);
    w.art.refresh(w,System.currentTimeMillis());
    check(w.art.pairs.size()==2&&w.art.marks.size()==4,"two connected portals, one horizontal frame and one tag");
   });
   onGlAfterFrame(game,()->{
    checkGl("graffiti texture and water shader");
    check(!game.renderer.art.textures.isEmpty(),"tag texture created");
    for(boolean flight:new boolean[]{false,true}){
     w.flying=flight;w.x=48.5f;w.y=38.61f;w.z=40.7f;game.art.cross(w,0,0,0);
     check(w.x==60.5f&&w.z==39.5f,"portal exit without ground");
     float height=w.y;game.tick(.05f);
     check(flight?w.y==height:w.y<height,"flying stays level and walking falls");
    }
    w.set(48,40,40,19);check(game.art.water(w,48,37,40),"mixed pair activation");
    w.x=48.5f;w.y=37.3f;w.z=45.5f;w.flying=false;game.velocityY=-17;
    game.tick(.05f);
    check(w.z==39.5f&&game.pushZ < -16,"fast fall launches through wall");
    game.tick(.05f);check(w.z<39,"launch continues after arrival");
    game.art.paint(w,new int[]{45,38,40,45,38,41},false);
    check(w.art.marks.size()==3&&w.get(45,38,40)==9,"eraser preserves block");
    for(int i=0;i<12;i++)for(int j=0;j<8;j++)
     if(i==0||j==0||i==11||j==7)w.set(41+i,42-j,31,i==10&&j==0?20:18);
    check(game.art.water(w,42,36,31),"wide portal with offset address");
    w.art.refresh(w,System.currentTimeMillis());
    check(w.art.pairs.size()==4,"pair wide portal with original size");
   });
   onGlAfterFrame(game,()->checkGl("wide portal rendering"));
  }finally{
   onGl(game,()->{activity.world=original;game.replace(original);game.art.name=previous;game.art.flash=0;});
   runOnMainSync(()->activity.paused=paused);
  }
 }
 void testStory(MainActivity activity,GameView game)throws Exception{
  runOnMainSync(()->{activity.getPreferences(0).edit().putBoolean("storyIntroduced",true).apply();activity.switchMode(1);});awaitSlot(activity,1);
  check(!game.world.flying&&game.world.progress.tool()==0,"new story starts walking without tools");check(game.world.get(30,30,30)!=11,"story does not reuse creative blocks");
  float[] spawn=new float[3];CountDownLatch setup=new CountDownLatch(1);game.gl.queueEvent(()->{synchronized(game.world){World w=game.world;spawn[0]=w.x;spawn[1]=w.y;spawn[2]=w.z;for(int x=44;x<=52;x++)for(int z=40;z<=52;z++){w.set(x,32,z,3);for(int y=33;y<=38;y++)w.set(x,y,z,0);}w.x=48.5f;w.y=34.6f;w.z=48.5f;w.yaw=0;w.pitch=0;w.set(48,34,45,2);game.renderer.dirty(48,45);}setup.countDown();});check(setup.await(30,TimeUnit.SECONDS),"story mining fixture ready");
  tap(game,game.hud.mineX,game.hud.actionY);Thread.sleep(120);check(game.world.get(48,34,45)==2,"brief tap does not instantly mine story blocks");
  stickEvent(game,0,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});boolean collected=false;for(int i=0;i<60&&!collected;i++){Thread.sleep(50);synchronized(game.world){collected=game.world.progress.inventory[2]==1;}}stickEvent(game,1,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});check(collected&&game.world.get(48,34,45)==0,"holding mine gathers a finite resource");
  synchronized(game.world){game.world.set(48,34,45,3);}stickEvent(game,0,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});Thread.sleep(600);stickEvent(game,1,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});check(game.world.get(48,34,45)==3&&game.world.progress.inventory[3]==0,"hand cannot mine locked stone");
  tap(game,game.hud.placeX,game.hud.actionY);CountDownLatch placed=new CountDownLatch(1);game.gl.queueEvent(placed::countDown);check(placed.await(30,TimeUnit.SECONDS),"story placement processed");check(game.world.get(48,34,46)==2&&game.world.progress.inventory[2]==0,"placing consumes collected dirt");tap(game,game.hud.placeX,game.hud.actionY);Thread.sleep(150);check(game.world.get(48,34,47)==0&&game.world.progress.inventory[2]==0,"empty inventory cannot create blocks");
  runOnMainSync(()->{synchronized(game.world){game.world.progress.inventory[2]=8;}activity.chapter();});clickText("Auftrag abschließen");for(int i=0;i<30&&game.world.progress.chapter<1;i++)Thread.sleep(100);check(game.world.progress.tool()==1&&game.world.progress.inventory[2]==0,"story dialog trades dirt for first tool");clickText("Weiter sammeln");
  runOnMainSync(()->{synchronized(game.world){game.world.progress.chapter=2;game.world.progress.inventory[5]=1;}activity.storyMenu();});clickText("4 Bretter");for(int i=0;i<30&&game.world.progress.inventory[9]!=4;i++)Thread.sleep(100);check(game.world.progress.inventory[9]==4&&game.world.progress.inventory[5]==0,"workbench UI crafts finite planks");clickText("Weiterbauen");
  runOnMainSync(()->activity.switchMode(0));awaitSlot(activity,0);check(game.world.get(30,30,30)==11&&!game.world.story,"creative world preserved after story switch");World stored=World.decode(activity.slotFile(1).readFully());check(stored.story&&stored.progress.chapter==2&&stored.progress.inventory[9]==4,"story progress stored separately");
  runOnMainSync(()->activity.switchMode(1));awaitSlot(activity,1);check(game.world.progress.inventory[9]==4&&game.world.progress.tool()==2,"story restores inventory and tools");
  CountDownLatch clean=new CountDownLatch(1);game.gl.queueEvent(()->{synchronized(game.world){World w=game.world;for(int x=44;x<=52;x++)for(int z=40;z<=52;z++)for(int y=32;y<=38;y++)w.set(x,y,z,0);w.x=spawn[0];w.y=spawn[1];w.z=spawn[2];w.yaw=.55f;w.pitch=-.38f;w.selected=9;for(VoxelRenderer.Mesh mesh:game.renderer.meshes)mesh.dirty=true;}clean.countDown();});check(clean.await(30,TimeUnit.SECONDS),"story showcase ready");
 }
 void onGl(GameView game,Runnable task)throws Exception{
  CountDownLatch done=new CountDownLatch(1);Throwable[] error=new Throwable[1];
  game.gl.queueEvent(()->{try{synchronized(game.world){task.run();}}catch(Throwable t){error[0]=t;}finally{done.countDown();}});
  check(done.await(30,TimeUnit.SECONDS),"survival GL operation completed");if(error[0]!=null)throw new AssertionError(error[0]);
 }
 void onGlAfterFrame(GameView game,Runnable task)throws Exception{
  // queueEvent alone can run while a preserved EGL context is not current
  // after QR/orientation/home transitions. Observe a real rendered frame first.
  long[] previous=new long[1];onGl(game,()->previous[0]=game.renderer.last);game.gl.requestRender();
  for(int i=0;i<100;i++){
   Thread.sleep(10);boolean[] ready=new boolean[1];onGl(game,()->ready[0]=game.renderer.last!=previous[0]);
   if(ready[0]){onGl(game,task);return;}
  }
  throw new AssertionError("No rendered EGL frame before GPU validation");
 }
 void testSurvival(MainActivity activity,GameView game)throws Exception{
  World original=game.world;
  runOnMainSync(()->{activity.paused=true;activity.handler.removeCallbacks(activity.autosave);});
  try{
   onGl(game,()->{
    World w=new World(5150,true);java.util.Arrays.fill(w.blocks,(byte)0);w.nature.springs.clear();w.nature.active.clear();java.util.Arrays.fill(w.nature.levels,(byte)0);
    for(int x=0;x<World.W;x++)for(int z=0;z<World.D;z++)w.blocks[World.index(x,32,z)]=3;
    w.x=48.5f;w.y=34.62f;w.z=48.5f;w.yaw=0;w.pitch=-.32f;w.survival.time=510;w.progress.chapter=5;w.progress.sword=true;
    w.survival.mobs.add(new Survival.Mob(48.5f,34.62f,46.5f));game.replace(w);activity.world=w;
   });
   runOnMainSync(()->activity.paused=false);
   stickEvent(game,0,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});for(int i=0;i<120;i++){Thread.sleep(50);boolean gone;synchronized(game.world){gone=game.world.survival.mobs.isEmpty();}if(gone)break;}stickEvent(game,1,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});
   runOnMainSync(()->activity.paused=true);
   onGl(game,()->check(game.world.survival.mobs.isEmpty(),"held attack button defeats an aimed enemy using the sword"));
   onGl(game,()->{World w=game.world;w.set(48,33,46,15);w.progress.buckets=1;w.yaw=0;w.pitch=-.55f;game.renderer.dirty(48,46);});
   runOnMainSync(()->activity.paused=false);stickEvent(game,0,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});Thread.sleep(200);stickEvent(game,1,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});
   runOnMainSync(()->activity.paused=true);
   onGl(game,()->{check(game.world.get(48,33,46)==0&&game.world.progress.inventory[15]==1&&game.world.progress.buckets==0,"touch mining scoops lava into a finite bucket");game.world.selected=15;game.world.set(48,33,45,3);game.renderer.dirty(48,45);});
   runOnMainSync(()->activity.paused=false);tap(game,game.hud.placeX,game.hud.actionY);runOnMainSync(()->activity.paused=true);
   onGl(game,()->check(game.world.get(48,33,46)==15&&game.world.progress.inventory[15]==0&&game.world.progress.buckets==1,"touch placement pours lava and returns an empty bucket"));
   runOnMainSync(activity::storyMenu);clickText("Nachtgegner:");check(!game.world.survival.enemiesEnabled,"Story settings can disable night enemies");clickText("Weiterbauen");
   runOnMainSync(()->activity.paused=true);
   onGl(game,()->{
    World w=game.world;w.survival.enemiesEnabled=true;w.survival.time=520;w.yaw=0;w.pitch=-.08f;
    w.survival.mobs.add(new Survival.Mob(48.5f,34.62f,43.5f));w.set(46,33,46,11);game.renderer.dirty(46,46);
   });
   Thread.sleep(800);
   onGl(game,()->check(GLES20.glGetError()==GLES20.GL_NO_ERROR,"night lighting, lava and enemy meshes render without OpenGL errors"));
   android.graphics.Bitmap night=smallScreenshot();if(night!=null){emitScreenshot(night,"nightScreenshot");night.recycle();}
   float frozen=game.world.survival.time;Thread.sleep(200);check(game.world.survival.time==frozen,"paused game freezes night and enemies");
   World loaded=World.decode(game.world.encode());check(loaded.survival.night()&&loaded.survival.mobs.size()==1&&loaded.get(48,33,46)==15&&loaded.progress.sword,"night, enemies, lava and equipment survive a save/reload");
  }finally{
   onGl(game,()->{game.replace(original);activity.world=original;});
   runOnMainSync(()->{activity.paused=false;activity.save();activity.handler.postDelayed(activity.autosave,30000);});
   activity.disk.submit(()->{}).get(30,TimeUnit.SECONDS);
  }
 }
 void testNature(MainActivity activity,GameView game)throws Exception{
  World original=game.world;
  runOnMainSync(()->{activity.paused=true;activity.handler.removeCallbacks(activity.autosave);});
  try{
   onGl(game,()->{
    World w=new World(5150,true,false);java.util.Arrays.fill(w.blocks,(byte)0);
    for(int x=0;x<World.W;x++)for(int z=0;z<World.D;z++)w.set(x,32,z,3);
    w.x=48.5f;w.y=34.62f;w.z=48.5f;w.yaw=0;w.pitch=-.55f;
    w.progress.chapter=5;w.progress.buckets=1;w.set(48,33,46,10);
    game.replace(w);activity.world=w;
   });
   runOnMainSync(()->activity.paused=false);
   stickEvent(game,0,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});
   for(int attempt=0;attempt<100;attempt++){boolean filled;synchronized(game.world){filled=game.world.progress.inventory[10]==1;}if(filled)break;Thread.sleep(50);}
   stickEvent(game,1,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});
   runOnMainSync(()->activity.paused=true);
   onGl(game,()->{
    check(game.world.get(48,33,46)==10&&game.world.progress.inventory[10]==1&&game.world.progress.buckets==0,"touch fills water bucket and natural water refills");
    game.world.set(48,33,46,0);game.world.set(48,33,45,3);game.world.selected=10;
   });
   runOnMainSync(()->activity.paused=false);tap(game,game.hud.placeX,game.hud.actionY);runOnMainSync(()->activity.paused=true);
   onGl(game,()->{
    World w=game.world;check(w.get(48,33,46)==10&&w.progress.buckets==1&&w.progress.inventory[10]==0,"touch pours water and returns empty bucket");
    for(int i=0;i<80;i++)w.nature.tick(w,.05f);
    check(w.get(49,33,46)==10,"poured water flows on the device");
    w.set(52,33,46,15);w.set(53,33,46,4);
    for(int i=0;i<80;i++)w.nature.tick(w,.05f);
    check(w.get(52,33,46)==3,"water-lava contact produces stone on the device");
    w.set(44,33,43,15);w.set(43,33,43,4);
    for(int i=0;i<80;i++)w.nature.tick(w,.05f);
    check(w.get(43,33,43)==8,"lava heat makes glass on the device");
    w.set(40,33,43,1);w.set(41,33,43,2);
    for(int i=0;i<800;i++)w.nature.tick(w,.05f);
    check(w.get(41,33,43)==1,"exposed dirt regrows grass on the device");
    try{World restored=World.decode(w.encode());
    check(java.util.Arrays.equals(w.blocks,restored.blocks)&&java.util.Arrays.equals(w.nature.levels,restored.nature.levels),"nature and flowing liquids survive save/reload on the device");}catch(java.io.IOException e){throw new AssertionError(e);}
   });
   runOnMainSync(activity::storyMenu);clickText("Flüssigkeiten fließen:");check(!game.world.nature.flowEnabled,"Story menu can pause fluid flow");
   // Keep the real menu open; its asynchronous dismiss callback must not resume play during this assertion.
   float[] frozen=new float[1];byte[][] blocks=new byte[1][];
   onGl(game,()->{frozen[0]=game.world.survival.time;blocks[0]=game.world.blocks.clone();});Thread.sleep(600);
   onGl(game,()->check(game.world.survival.time==frozen[0]&&java.util.Arrays.equals(blocks[0],game.world.blocks),"menus freeze nature and survival together"));
   clickText("Weiterbauen");
  }finally{
   onGl(game,()->{game.replace(original);activity.world=original;});
   runOnMainSync(()->{activity.paused=false;activity.save();activity.handler.postDelayed(activity.autosave,30000);});
   activity.disk.submit(()->{}).get(30,TimeUnit.SECONDS);
  }
 }
 void testForge(MainActivity activity,GameView game)throws Exception{
  World original=game.world;World fixture=new World(20261027,false);java.util.Arrays.fill(fixture.blocks,(byte)0);fixture.forge.initialize(fixture);
  fixture.story=true;fixture.progress.chapter=7;fixture.nature.flowEnabled=false;fixture.survival.enemiesEnabled=false;fixture.survival.time=180;
  for(int x=24;x<=38;x++)for(int z=24;z<=38;z++)fixture.set(x,4,z,3);
  fixture.set(30,5,35,3);fixture.set(30,6,35,3);fixture.x=30.5f;fixture.y=8.62f;fixture.z=35.5f;fixture.yaw=.1f;fixture.pitch=-.5f;
  int[] pattern=Forge.pattern(28,6,29,0,false);
  for(int n=0;n<6;n++){int cell=pattern[n];fixture.set(cell%World.W,5,cell/World.W%World.D,15);fixture.set(cell%World.W,6,cell/World.W%World.D,Forge.PATTERN[n][2]);}
  fixture.set(32,5,30,15);fixture.set(32,6,30,13);
  runOnMainSync(()->{activity.paused=true;activity.handler.removeCallbacks(activity.autosave);});
  try{
   onGl(game,()->{game.replace(fixture);activity.world=fixture;});runOnMainSync(()->activity.paused=false);
   boolean heated=false;for(int n=0;n<300;n++){synchronized(fixture){heated=fixture.forge.heat(32,6,30)>=.3f;}if(heated)break;Thread.sleep(50);}
   check(heated,"live game clock heats ore and hidden ritual on Android");
   runOnMainSync(()->activity.paused=true);onGl(game,()->{});
   byte[] before;int age;synchronized(fixture){before=fixture.blocks.clone();age=fixture.forge.ores.get(World.index(32,6,30));World saved=World.decode(fixture.encode());check(saved.forge.ores.size()==1&&saved.forge.rituals.size()==1,"Android save/reload preserves both forge timers");}
   Thread.sleep(700);synchronized(fixture){check(java.util.Arrays.equals(before,fixture.blocks)&&fixture.forge.ores.get(World.index(32,6,30))==age,"menus freeze active smelting and ritual progress");}
   android.graphics.Bitmap heatedImage=smallScreenshot();if(heatedImage!=null){emitScreenshot(heatedImage,"forgeHeatScreenshot");heatedImage.recycle();}
   runOnMainSync(()->activity.paused=false);
   boolean finished=false;for(int n=0;n<600;n++){synchronized(fixture){finished=fixture.get(32,6,30)==16&&fixture.get(Math.min(pattern[2],pattern[3])%World.W,6,Math.min(pattern[2],pattern[3])/World.W%World.D)==11;}if(finished)break;Thread.sleep(50);}
   check(finished,"real-time Android reactions produce raw iron and a glowstone");
   int lava=0;synchronized(fixture){for(int cell:pattern)if(fixture.get(cell%World.W,5,cell/World.W%World.D)==15)lava++;}check(lava==6,"Android ritual leaves six reusable lava sources");
   runOnMainSync(()->activity.paused=true);onGl(game,()->{float dx=32.5f-fixture.x,dz=30.5f-fixture.z;fixture.yaw=(float)Math.atan2(-dx,-dz);fixture.pitch=(float)Math.atan2(6.5f-fixture.y,Math.sqrt(dx*dx+dz*dz));});
   game.gl.requestRender();Thread.sleep(200);android.graphics.Bitmap readyImage=smallScreenshot();if(readyImage!=null){emitScreenshot(readyImage,"forgeReadyScreenshot");readyImage.recycle();}
   runOnMainSync(()->activity.paused=false);stickEvent(game,0,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});
   boolean collected=false;for(int n=0;n<100;n++){synchronized(fixture){collected=fixture.progress.iron==1;}if(collected)break;Thread.sleep(50);}
   stickEvent(game,1,new int[]{5},new float[][]{{game.hud.mineX,game.hud.actionY}});check(collected&&fixture.get(32,6,30)==0,"touch mining raw iron yields exactly one iron bar");
  }finally{runOnMainSync(()->activity.paused=true);onGl(game,()->{game.replace(original);activity.world=original;});runOnMainSync(()->{activity.paused=false;activity.save();activity.handler.postDelayed(activity.autosave,30000);});activity.disk.submit(()->{}).get(30,TimeUnit.SECONDS);}
 }
 boolean worldExists(WorldLibrary library,String id)throws Exception{for(SavedWorld entry:library.list())if(entry.id.equals(id))return true;return false;}
 void deleteViaUi(MainActivity activity,String name,boolean confirm)throws Exception{
  runOnMainSync(activity::showHome);clickText("Welten verwalten");clickText(name);clickText("Welt löschen");
  if(confirm){
   waitForIdleSync();
   boolean locked=false;
   for(int attempt=0;attempt<30&&!locked;attempt++){
    android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
    locked=root!=null&&root.findAccessibilityNodeInfosByText("Dauerhaft löschen").stream().anyMatch(node->!node.isEnabled());
    if(!locked)Thread.sleep(50);
   }
   check(locked,"deletion is initially locked");
   Thread.sleep(3300);
  }
  clickText(confirm?"Dauerhaft löschen":"Abbrechen");
  for(int n=0;n<100&&activity.busy;n++)Thread.sleep(50);activity.disk.submit(()->{}).get(30,TimeUnit.SECONDS);waitForIdleSync();
 }
 void testRecentOnlineRemoval(MainActivity activity)throws Exception{
  android.content.SharedPreferences prefs=activity.getSharedPreferences("online-worlds",0);
  String previous=prefs.getString("worlds","{}");String stale=OnlineWorld.randomId(),keep=OnlineWorld.randomId();
  try{
   prefs.edit().putString("worlds",new org.json.JSONObject().put(stale,"Gelöschte Testwelt").put(keep,"Familienwelt behalten").toString()).commit();
   runOnMainSync(activity::onlineMenu);clickText("Beitreten / Öffnen");clickText("Gelöschte Testwelt");clickText("Abbrechen");
   check(new org.json.JSONObject(prefs.getString("worlds","{}")).has(stale),"cancel preserves recent world entry");
   runOnMainSync(activity.online::joinMenu);clickText("Gelöschte Testwelt");clickText("Aus Liste entfernen");
   org.json.JSONObject remaining=new org.json.JSONObject(prefs.getString("worlds","{}"));
   check(!remaining.has(stale)&&remaining.has(keep),"removing deleted remote world only forgets selected local entry without Firebase access");
   check(activity.online.session==null&&!activity.busy,"list cleanup does not start a network session");
  }finally{prefs.edit().putString("worlds",previous).commit();}
 }
 static final class SyncBackend implements FirebaseRest.ConnectionFactory {
  int attempts,stateReads,blockQueries,inventoryReads,writes,unexpected,status=200;long revision;
  String inventory="";int documentWrites,mergedPositions,nextCommitStatus=200;
  final java.util.List<org.json.JSONObject> commits=new java.util.ArrayList<>(),queries=new java.util.ArrayList<>();
  String snapshotTime="2026-10-31T12:00:02Z";
  org.json.JSONArray blockDocuments;int queryRequests,failQueryRequest=-1,returnedDocuments;
  String cachedQuery(org.json.JSONObject request)throws org.json.JSONException{
   org.json.JSONObject query=request.getJSONObject("structuredQuery");String lower="",after="";
   if(query.has("where"))lower=query.getJSONObject("where").getJSONObject("fieldFilter").getJSONObject("value").getString("timestampValue");
   if(query.has("startAt"))after=query.getJSONObject("startAt").getJSONArray("values").getJSONObject(1).getString("referenceValue");
   org.json.JSONArray result=new org.json.JSONArray();
   for(int i=0;i<blockDocuments.length();i++){
    org.json.JSONObject doc=blockDocuments.getJSONObject(i);String time=doc.getJSONObject("fields").getJSONObject("updatedAt").getString("timestampValue");
    if(!lower.isEmpty()&&!java.time.Instant.parse(time).isAfter(java.time.Instant.parse(lower)))continue;
    if(!after.isEmpty()&&doc.getString("name").compareTo(after)<=0)continue;
    result.put(new org.json.JSONObject().put("document",doc));returnedDocuments++;if(result.length()==200)break;
   }
   return result.toString();
  }
  @Override public java.net.HttpURLConnection open(java.net.URL url){
   attempts++;
   return new java.net.HttpURLConnection(url){
    final java.io.ByteArrayOutputStream body=new java.io.ByteArrayOutputStream();
    @Override public void connect(){}
    @Override public void disconnect(){}
    @Override public boolean usingProxy(){return false;}
    @Override public int getResponseCode(){if(url.getPath().endsWith(":runQuery")&&++queryRequests==failQueryRequest)return 503;if(url.getPath().endsWith(":commit")&&nextCommitStatus!=200){int code=nextCommitStatus;nextCommitStatus=200;return code;}return status;}
    @Override public java.io.OutputStream getOutputStream(){if(url.getPath().endsWith(":commit"))writes++;return body;}
    @Override public java.io.InputStream getErrorStream(){return new java.io.ByteArrayInputStream("{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\",\"message\":\"Read quota exceeded\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    @Override public java.io.InputStream getInputStream()throws IOException{
     String path=url.getPath(),response;
     if(path.endsWith(":batchGet")){stateReads++;String document="{\"fields\":{\"regions\":{\"mapValue\":{\"fields\":{\"s0\":{\"mapValue\":{\"fields\":{\"revision\":{\"integerValue\":\""+revision+"\"}}}}}}},\"players\":{\"mapValue\":{\"fields\":{}}}}}";try{response=new org.json.JSONArray().put(new org.json.JSONObject().put("found",new org.json.JSONObject(document)).put("readTime",snapshotTime)).toString();}catch(org.json.JSONException e){throw new IOException(e);}}
     else if(path.endsWith(":runQuery")){blockQueries++;try{queries.add(new org.json.JSONObject(body.toString("UTF-8")));}catch(org.json.JSONException e){throw new IOException(e);}response="[{\"document\":{\"name\":\"fixture/blocks/10_30_10\",\"updateTime\":\"2026-10-31T12:00:00Z\",\"fields\":{\"x\":{\"integerValue\":\"10\"},\"y\":{\"integerValue\":\"30\"},\"z\":{\"integerValue\":\"10\"},\"type\":{\"integerValue\":\"7\"},\"updatedAt\":{\"timestampValue\":\"2026-10-31T12:00:00Z\"}}}}]";}
     else if(path.endsWith(":commit")){
      try{
       org.json.JSONObject request=new org.json.JSONObject(body.toString("UTF-8"));commits.add(request);
       org.json.JSONArray changes=request.getJSONArray("writes"),results=new org.json.JSONArray();documentWrites+=changes.length();
       String time=java.time.Instant.now().toString();
       for(int i=0;i<changes.length();i++){
        org.json.JSONObject write=changes.getJSONObject(i);results.put(new org.json.JSONObject().put("updateTime",time));
        org.json.JSONArray transforms=write.optJSONArray("updateTransforms");boolean position=false,signal=false;
        if(transforms!=null)for(int j=0;j<transforms.length();j++){String field=transforms.getJSONObject(j).getString("fieldPath");if(field.endsWith(".revision")){revision++;signal=true;}if(field.startsWith("players."))position=true;}
        if(position&&signal)mergedPositions++;
       }
       response=new org.json.JSONObject().put("writeResults",results).put("commitTime",time).toString();
      }catch(org.json.JSONException e){throw new IOException(e);}
     }
     else if(path.endsWith("/inventory/main")){inventoryReads++;response=inventory;}
     else{unexpected++;throw new IOException("Unexpected fixture request");}
     if(path.endsWith(":runQuery")&&blockDocuments!=null)try{response=cachedQuery(new org.json.JSONObject(body.toString("UTF-8")));}catch(org.json.JSONException e){throw new IOException(e);}
     return new java.io.ByteArrayInputStream(response.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
   };
  }
 }
 static final String REFERENCE_FRAGMENT_SHADER="precision mediump float;uniform sampler2D uTex;uniform vec3 uFog;uniform float uAmbient;uniform vec4 uLamps[8];varying vec3 vWorld;varying vec2 vUv;varying float vLight;varying float vDistance;void main(){float brightness=uAmbient;for(int i=0;i<8;i++){brightness=max(brightness,uLamps[i].w*max(0.0,1.0-distance(vWorld,uLamps[i].xyz)/6.0));}vec3 c=texture2D(uTex,vUv).rgb*min(vLight,1.0)*(vLight>1.1?1.0:brightness);float f=smoothstep(27.0,55.0,vDistance);gl_FragColor=vec4(mix(c,uFog,f),1.0);}";
 void checkGl(String stage){int error=GLES20.glGetError();check(error==GLES20.GL_NO_ERROR,stage+" · OpenGL 0x"+Integer.toHexString(error));}
 void testResourceClues(GameView game)throws Exception{
  onGlAfterFrame(game,()->{
   VoxelRenderer r=game.renderer;World previous=r.world;int count=r.particleCount,size=r.creatures.size;World fixture=World.emptyOnlineTile(0);fixture.online=false;fixture.x=24.5f;fixture.y=15.6f;fixture.z=20.5f;
   for(int x=0;x<fixture.width;x++)for(int z=0;z<fixture.depth;z++)for(int y=1;y<=14;y++)fixture.blocks[fixture.idx(x,y,z)]=(byte)(y==14?1:3);fixture.blocks[fixture.idx(20,7,20)]=17;fixture.blocks[fixture.idx(24,6,20)]=20;fixture.blocks[fixture.idx(28,5,20)]=15;byte[] before=fixture.blocks.clone();
   try{r.world=fixture;r.particleCount=0;r.drawResourceClues();check(r.resourceClues.size()==3&&r.particleCount>0&&r.particleCount<=36,"actual renderer emits bounded clues for coal, crystal and lava");check(r.resourceHint.contains("tiefer"),"nearby surface clue supplies a readable digging-depth hint");check(java.util.Arrays.equals(before,fixture.blocks),"rendered discovery clues never edit the world");}finally{r.world=previous;r.particleCount=count;r.creatures.size=size;}
  });
 }
 void testTerrainAtlas(GameView game)throws Exception{
  onGlAfterFrame(game,()->{
   VoxelRenderer renderer=game.renderer;World old=renderer.world;World fixture=World.emptyOnlineTile(0);fixture.set(20,5,20,2);fixture.set(22,5,20,8);fixture.set(24,5,20,22);byte[] original=fixture.blocks.clone();
   int[] buffers=new int[2],textures=new int[1],framebuffers=new int[1];int program=0;android.graphics.Bitmap atlas=null;
   GLES20.glGenBuffers(2,buffers,0);GLES20.glGenTextures(1,textures,0);GLES20.glGenFramebuffers(1,framebuffers,0);
   try{
    try(java.io.InputStream stream=game.getContext().getAssets().open("blocks.png")){atlas=android.graphics.BitmapFactory.decodeStream(stream);}catch(IOException e){throw new AssertionError(e);}
    check(atlas.getWidth()==2048&&atlas.getHeight()==32,"actual packaged atlas dimensions match terrain UVs");
    VoxelRenderer.Mesh mesh=new VoxelRenderer.Mesh();mesh.buffer=buffers[0];mesh.glassBuffer=buffers[1];renderer.world=fixture;renderer.mesh(1,1,mesh);
    check(mesh.count==24&&mesh.glassCount==48,"actual renderer uploads opaque terrain and both glass materials to separate passes");
    String vertex="attribute vec3 aPos;attribute vec2 aUv;varying vec2 vUv;void main(){gl_Position=vec4((aPos.z-20.0)*2.0-1.0,(aPos.y-5.0)*2.0-1.0,0.0,1.0);vUv=aUv;}";
    String fragment="precision mediump float;uniform sampler2D uTex;varying vec2 vUv;void main(){gl_FragColor=texture2D(uTex,vUv);}";
    int vs=VoxelRenderer.shader(GLES20.GL_VERTEX_SHADER,vertex),fs=VoxelRenderer.shader(GLES20.GL_FRAGMENT_SHADER,fragment);program=GLES20.glCreateProgram();GLES20.glAttachShader(program,vs);GLES20.glAttachShader(program,fs);GLES20.glLinkProgram(program);GLES20.glDeleteShader(vs);GLES20.glDeleteShader(fs);
    GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,textures[0]);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_NEAREST);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_NEAREST);GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,1,1,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,null);
    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,framebuffers[0]);GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER,GLES20.GL_COLOR_ATTACHMENT0,GLES20.GL_TEXTURE_2D,textures[0],0);check(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)==GLES20.GL_FRAMEBUFFER_COMPLETE,"terrain atlas pixel target complete");
    GLES20.glViewport(0,0,1,1);GLES20.glDisable(GLES20.GL_CULL_FACE);GLES20.glDisable(GLES20.GL_DEPTH_TEST);GLES20.glDisable(GLES20.GL_BLEND);GLES20.glUseProgram(program);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,renderer.texture);GLES20.glUniform1i(GLES20.glGetUniformLocation(program,"uTex"),0);GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,mesh.buffer);
    int pos=GLES20.glGetAttribLocation(program,"aPos"),uv=GLES20.glGetAttribLocation(program,"aUv");GLES20.glEnableVertexAttribArray(pos);GLES20.glEnableVertexAttribArray(uv);GLES20.glVertexAttribPointer(pos,3,GLES20.GL_FLOAT,false,24,0);GLES20.glVertexAttribPointer(uv,2,GLES20.GL_FLOAT,false,24,12);GLES20.glDrawArrays(GLES20.GL_TRIANGLE_FAN,0,4);
    java.nio.ByteBuffer pixel=java.nio.ByteBuffer.allocateDirect(4);GLES20.glReadPixels(0,0,1,1,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixel);int expected=atlas.getPixel(80,16);check((pixel.get(0)&255)==android.graphics.Color.red(expected)&&(pixel.get(1)&255)==android.graphics.Color.green(expected)&&(pixel.get(2)&255)==android.graphics.Color.blue(expected),"actual uploaded opaque mesh samples dirt, not a different atlas tile");
    GLES20.glDisableVertexAttribArray(pos);GLES20.glDisableVertexAttribArray(uv);check(java.util.Arrays.equals(original,fixture.blocks),"actual mesh upload preserves world data");checkGl("actual terrain atlas rendering");
   }finally{renderer.world=old;if(atlas!=null)atlas.recycle();GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,0);GLES20.glViewport(0,0,renderer.width,renderer.height);GLES20.glEnable(GLES20.GL_DEPTH_TEST);GLES20.glEnable(GLES20.GL_CULL_FACE);GLES20.glDisable(GLES20.GL_BLEND);GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,0);GLES20.glDeleteBuffers(2,buffers,0);GLES20.glDeleteTextures(1,textures,0);GLES20.glDeleteFramebuffers(1,framebuffers,0);if(program!=0)GLES20.glDeleteProgram(program);}
  });
 }
 void testLightingEquivalence(GameView game)throws Exception{
  onGlAfterFrame(game,()->{
   checkGl("renderer before lighting comparison");
   String vertex="attribute vec2 aPos;uniform float uLight;uniform float uGlassTest;varying vec2 vUv;varying float vLight;varying float vDistance;varying vec3 vWorld;void main(){gl_Position=vec4(aPos,0.0,1.0);vWorld=vec3(144.0+aPos.x*3.0,30.0,144.0+aPos.y*3.0);vUv=vec2(0.5);vLight=uLight;vDistance=(30.0+(aPos.x+1.0)*20.0)*(1.0-uGlassTest);}";
   int[] programs=new int[2],textures=new int[2],framebuffer=new int[1];
   GLES20.glGenTextures(2,textures,0);GLES20.glGenFramebuffers(1,framebuffer,0);
   try{
    GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
    for(int i=0;i<2;i++){
     GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,textures[i]);
     GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_NEAREST);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_NEAREST);
     java.nio.ByteBuffer texel=java.nio.ByteBuffer.allocateDirect(4);texel.put(new byte[]{(byte)200,100,50,(byte)255}).flip();
     GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,i==0?1:64,i==0?1:64,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,i==0?texel:null);
     int vs=VoxelRenderer.shader(GLES20.GL_VERTEX_SHADER,vertex),fs=VoxelRenderer.shader(GLES20.GL_FRAGMENT_SHADER,i==0?REFERENCE_FRAGMENT_SHADER:VoxelRenderer.FRAGMENT_SHADER);
     int program=GLES20.glCreateProgram();programs[i]=program;GLES20.glAttachShader(program,vs);GLES20.glAttachShader(program,fs);GLES20.glLinkProgram(program);
     int[] linked=new int[1];GLES20.glGetProgramiv(program,GLES20.GL_LINK_STATUS,linked,0);check(linked[0]!=0,"lighting comparison program links");GLES20.glDeleteShader(vs);GLES20.glDeleteShader(fs);checkGl("lighting texture and program "+i);
    }
    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,framebuffer[0]);GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER,GLES20.GL_COLOR_ATTACHMENT0,GLES20.GL_TEXTURE_2D,textures[1],0);
    check(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)==GLES20.GL_FRAMEBUFFER_COMPLETE,"lighting comparison target complete");
    GLES20.glViewport(0,0,64,64);GLES20.glDisable(GLES20.GL_DEPTH_TEST);GLES20.glDisable(GLES20.GL_CULL_FACE);GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,0);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,textures[0]);
    java.nio.FloatBuffer vertices=java.nio.ByteBuffer.allocateDirect(8*4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();vertices.put(new float[]{-1,-1,1,-1,-1,1,1,1}).flip();
    checkGl("lighting framebuffer and vertex setup");
    java.nio.ByteBuffer pixels=java.nio.ByteBuffer.allocateDirect(64*64*4);byte[][] captured={new byte[64*64*4],new byte[64*64*4]};
    float[] lamps=new float[32];for(int i=0;i<8;i++){lamps[i*4]=144+i%3;lamps[i*4+1]=30;lamps[i*4+2]=144-i%3;lamps[i*4+3]=i==0?1:.4f;}
    for(float ambient:new float[]{.12f,.5f,.99f,1})for(float light:new float[]{.49f,1,1.2f}){
     for(int i=0;i<2;i++){
      int program=programs[i];GLES20.glUseProgram(program);int position=GLES20.glGetAttribLocation(program,"aPos");GLES20.glEnableVertexAttribArray(position);vertices.position(0);GLES20.glVertexAttribPointer(position,2,GLES20.GL_FLOAT,false,0,vertices);
      GLES20.glUniform1f(GLES20.glGetUniformLocation(program,"uAmbient"),ambient);GLES20.glUniform1f(GLES20.glGetUniformLocation(program,"uLight"),light);GLES20.glUniform1i(GLES20.glGetUniformLocation(program,"uTex"),0);GLES20.glUniform3f(GLES20.glGetUniformLocation(program,"uFog"),.5f,.7f,.9f);GLES20.glUniform4fv(GLES20.glGetUniformLocation(program,"uLamps[0]"),8,lamps,0);
      checkGl("lighting uniforms "+i+" ambient "+ambient+" light "+light);GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);checkGl("lighting draw "+i);pixels.clear();GLES20.glReadPixels(0,0,64,64,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixels);pixels.position(0);pixels.get(captured[i]);checkGl("lighting readback "+i);check(captured[i][3]!=(byte)0,"lighting comparison draws opaque pixels");GLES20.glDisableVertexAttribArray(position);
     }
     check(java.util.Arrays.equals(captured[0],captured[1]),"lighting pixels match 0.8.3 at ambient "+ambient+" and face/emission "+light);
    }
    int glassProgram=programs[1];GLES20.glUseProgram(glassProgram);GLES20.glDisable(GLES20.GL_BLEND);GLES20.glUniform1f(GLES20.glGetUniformLocation(glassProgram,"uGlassTest"),1);GLES20.glUniform1f(GLES20.glGetUniformLocation(glassProgram,"uGlassPass"),1);GLES20.glUniform1f(GLES20.glGetUniformLocation(glassProgram,"uLight"),1);GLES20.glUniform4fv(GLES20.glGetUniformLocation(glassProgram,"uLamps[0]"),8,new float[32],0);
    int position=GLES20.glGetAttribLocation(glassProgram,"aPos");GLES20.glEnableVertexAttribArray(position);vertices.position(0);GLES20.glVertexAttribPointer(position,2,GLES20.GL_FLOAT,false,0,vertices);int[][] samples=new int[3][4];
    for(int sample=0;sample<3;sample++){
     GLES20.glUniform1f(GLES20.glGetUniformLocation(glassProgram,"uAmbient"),sample==2?.12f:1);GLES20.glUniform3f(GLES20.glGetUniformLocation(glassProgram,"uGlassEye"),sample==1?160:144,sample==1?30.3f:40,144);GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);pixels.clear();GLES20.glReadPixels(0,0,64,64,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixels);for(int channel=0;channel<4;channel++)samples[sample][channel]=pixels.get((32*64+32)*4+channel)&255;
    }
    check(samples[0][3]>=84&&samples[0][3]<=90,"glass has clearly visible base opacity around 34 percent");check(samples[1][3]>samples[0][3]+25&&samples[1][3]<=140,"glass becomes more reflective and opaque at grazing angles");check(Math.abs(samples[0][0]-samples[1][0])+Math.abs(samples[0][1]-samples[1][1])+Math.abs(samples[0][2]-samples[1][2])>4,"glass reflection color changes with the viewing direction");check(samples[2][0]+samples[2][1]+samples[2][2]<samples[0][0]+samples[0][1]+samples[0][2],"night glass reflections respect available light instead of glowing");GLES20.glDisableVertexAttribArray(position);
    GLES20.glEnableVertexAttribArray(position);
    GLES20.glUniform1f(GLES20.glGetUniformLocation(glassProgram,"uAmbient"),1);
    int[] waterAlpha=new int[5];
    for(int sample=0;sample<5;sample++){
     // Shallow, deep, grazing angle, and the two vertical aquarium axes.
     float code=sample==1?-10:sample==3?-17:sample==4?-33:-1;
     GLES20.glUniform1f(GLES20.glGetUniformLocation(glassProgram,"uLight"),code);
     GLES20.glUniform3f(GLES20.glGetUniformLocation(glassProgram,"uGlassEye"),sample==2||sample==3?160:144,sample<2?40:30,sample==4?160:144);
     GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);pixels.clear();
     GLES20.glReadPixels(32,32,1,1,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixels);
     waterAlpha[sample]=pixels.get(3)&255;
    }
    check(waterAlpha[0]>35&&waterAlpha[0]<65&&waterAlpha[1]>waterAlpha[0]+70&&waterAlpha[2]>waterAlpha[1],"shallow water clear, deeper water denser, grazing surface reflective");
    check(Math.abs(waterAlpha[3]-waterAlpha[0])<4&&Math.abs(waterAlpha[4]-waterAlpha[0])<4,"side panes transmit light on both axes");
    // Blend a water layer and a glass pane over an orange fish and a dark background.
    GLES20.glEnable(GLES20.GL_BLEND);GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA);
    int contrast=0;
    for(int sample=0;sample<2;sample++){
     GLES20.glClearColor(1-sample,.3f,0,1);GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
     for(float code:new float[]{-33,.88f}){
      GLES20.glUniform1f(GLES20.glGetUniformLocation(glassProgram,"uLight"),code);
      GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
     }
     pixels.clear();GLES20.glReadPixels(32,32,1,1,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixels);
     contrast+=(sample==0?1:-1)*(pixels.get(0)&255);
    }
    check(contrast>115&&contrast<155,"fish contrast survives water and glass");
    GLES20.glDisable(GLES20.GL_BLEND);GLES20.glDisableVertexAttribArray(position);
    check(GLES20.glGetError()==GLES20.GL_NO_ERROR,"lighting equivalence has no OpenGL errors");
   }finally{
    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,0);GLES20.glDeleteFramebuffers(1,framebuffer,0);GLES20.glDeleteTextures(2,textures,0);for(int program:programs)if(program!=0)GLES20.glDeleteProgram(program);
    GLES20.glEnable(GLES20.GL_DEPTH_TEST);GLES20.glEnable(GLES20.GL_CULL_FACE);GLES20.glViewport(0,0,game.renderer.width,game.renderer.height);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,game.renderer.texture);
   }
  });
 }
 void testSyncRequests(MainActivity activity,GameView game)throws Exception{
  SyncBackend backend=new SyncBackend();FirebaseRest rest=new FirebaseRest(activity,backend);rest.uid="fixture-parent";rest.token="fixture-token";rest.expires=System.currentTimeMillis()+3600000;
  OnlineSession session=new OnlineSession(activity,rest,new OnlineWorld(OnlineWorld.randomId(),OnlineWorld.randomId()),"Test",new OnlineSession.Listener(){public void loaded(World w,String n){}public void problem(String text,boolean fatal){}});
  try{
   session.world=World.onlineSpace(123,2);session.side=2;session.px=session.world.x;session.py=session.world.y;session.pz=session.world.z;session.lastX=session.px;session.lastY=session.py;session.lastZ=session.pz;session.lastHeartbeat=System.currentTimeMillis();session.loading=false;session.healthy=true;
   for(int id=0;id<4;id++){OnlineSession.Region region=new OnlineSession.Region(id);region.generated=true;region.revision=0;session.regions.put(id,region);}
   for(int i=0;i<8;i++)session.poll();
   check(backend.stateReads==8&&backend.blockQueries==0&&backend.inventoryReads==0&&backend.writes==0&&backend.unexpected==0,"unchanged worlds read exactly one shared document per cycle, no block, member or inventory polls");
   backend.revision=1;session.poll();onGl(game,()->{});
   check(backend.blockQueries==1&&session.world.get(10,30,10)==7,"one changed region fetches and applies the peer block update");
   session.poll();check(backend.blockQueries==1,"cached region revision suppresses duplicate block reads");
   org.json.JSONObject firstQuery=backend.queries.get(0);
   check(firstQuery.getString("readTime").equals(backend.snapshotTime)&&session.regions.get(0).watermark.equals(backend.snapshotTime),"overview and blocks use one completed server snapshot");
   check(firstQuery.getJSONObject("structuredQuery").getJSONObject("select").getJSONArray("fields").length()==6,"block transfer omits unused author fields");
   backend.revision++;session.poll();
   org.json.JSONObject delta=backend.queries.get(1).getJSONObject("structuredQuery").getJSONObject("where").getJSONObject("fieldFilter");
   check(delta.getString("op").equals("GREATER_THAN")&&delta.getJSONObject("value").getString("timestampValue").equals(backend.snapshotTime),"delta starts strictly after the completed snapshot, never at last block timestamp");
   Story updated=new Story();updated.inventory[2]=4;backend.inventory="{\"updateTime\":\"2026-10-31T12:00:01Z\",\"fields\":"+session.inventoryFields(updated,"").toString()+"}";
   session.inventoryUncertain=true;session.poll();session.poll();onGl(game,()->{});
   check(backend.inventoryReads==1&&session.inventory.inventory[2]==4,"an ambiguous write response reconciles inventory once instead of polling it forever");
   session.players=java.util.Collections.singletonList(new OnlineSession.Player(rest.uid,FirebaseRest.fields("name","Self","sector",0,"x",0,"y",0,"z",0,"yaw",0,"banned",false)));
   check(!session.hasPeers(),"own presence does not activate the faster multiplayer loop");
   session.players=java.util.Collections.singletonList(new OnlineSession.Player("fixture-peer",FirebaseRest.fields("name","Peer","sector",0,"x",0,"y",0,"z",0,"yaw",0,"banned",false)));
   session.lastHeartbeat=System.currentTimeMillis()-2500;session.lastX=session.px-1;
   check(session.hasPeers()&&session.duePresence()!=null,"active peer enables a position update after two seconds");
   session.players=java.util.Collections.emptyList();check(session.duePresence()==null,"without a peer the same movement waits for five seconds");
   session.lastX=session.px;session.lastHeartbeat=System.currentTimeMillis();
   backend.status=429;session.poll();long until=session.nextAttempt;int requests=backend.attempts;for(int i=0;i<10;i++)session.poll();
   check(!session.healthy&&until-System.currentTimeMillis()>55000&&backend.attempts==requests,"actual HTTP 429 pauses building and prevents immediate repeated network requests");
   String savedFailure=activity.getSharedPreferences("online-diagnostics",0).getString("failureReport","");
   check(savedFailure.contains("HTTP-Anfragen:")&&savedFailure.contains("Empfangene Dokumente:")&&savedFailure.contains("RESOURCE_EXHAUSTED")&&!savedFailure.contains("fixture-token"),"quota failure preserves counters and sanitized error across restart");
   backend.status=200;session.nextAttempt=0;session.poll();check(session.healthy&&session.failures==0,"successful reconnect restores the session");
  }finally{session.close();}
 }
 OnlineSession cachedSession(MainActivity activity,SyncBackend backend,OnlineWorld invitation,java.io.File directory)throws Exception{
  FirebaseRest rest=new FirebaseRest(activity,backend);rest.uid="fixture-parent";rest.token="fixture-token";rest.expires=System.currentTimeMillis()+3600000;
  OnlineSession session=new OnlineSession(activity,rest,invitation,"Test",new OnlineSession.Listener(){public void loaded(World w,String n){}public void problem(String t,boolean f){}});
  session.seed=123;session.side=2;session.world=World.onlineSpace(123,2);session.px=48.5f;session.pz=48.5f;
  session.regionCache=new OnlineRegionCache(directory,invitation.id,123,2);session.announcedReadTime=backend.snapshotTime;
  session.announcedRegions=new org.json.JSONObject().put("s0",new org.json.JSONObject().put("mapValue",new org.json.JSONObject().put("fields",FirebaseRest.fields("revision",backend.revision))));
  return session;
 }
 void finishCache(OnlineSession session)throws Exception{session.close();check(session.regionCache.writer.awaitTermination(10,TimeUnit.SECONDS),"cache writer finishes detached snapshots");}
 void testPersistentRegionCache(MainActivity activity)throws Exception{
  OnlineWorld invitation=new OnlineWorld(OnlineWorld.randomId(),OnlineWorld.randomId());java.io.File directory=new java.io.File(activity.getCacheDir(),"cache-fixture-"+invitation.id);
  SyncBackend backend=new SyncBackend();backend.blockDocuments=new org.json.JSONArray();backend.revision=3000;
  for(int i=0;i<3000;i++)backend.blockDocuments.put(new org.json.JSONObject().put("name",String.format(java.util.Locale.ROOT,"fixture/blocks/%04d",i)).put("updateTime","2026-10-31T12:00:00Z")
    .put("fields",FirebaseRest.fields("x",i%96,"y",30,"z",i/96,"type",i==0?0:7,"renewable",false).put("updatedAt",new org.json.JSONObject().put("timestampValue","2026-10-31T12:00:00Z"))));
  OnlineSession cold=cachedSession(activity,backend,invitation,directory);
  try{cold.syncVisible(true);check(backend.returnedDocuments==12000,"cold join reads fixture history in four regions");check(cold.world.get(10,30,10)==7&&cold.world.get(0,30,0)==0,"cold history restores placed and removed blocks");}finally{finishCache(cold);}
  int queries=backend.blockQueries,documents=backend.returnedDocuments;
  OnlineSession warm=cachedSession(activity,backend,invitation,directory);
  try{warm.syncVisible(true);check(backend.blockQueries==queries&&backend.returnedDocuments==documents,"warm unchanged join reads zero block documents and no empty queries");check(warm.world.get(10,30,10)==7&&warm.world.get(0,30,0)==0,"warm join overlays the complete cached base onto fresh terrain");}finally{finishCache(warm);}
  backend.revision++;backend.snapshotTime="2026-10-31T12:00:04Z";
  org.json.JSONObject peer=backend.blockDocuments.getJSONObject(10);peer.put("updateTime","2026-10-31T12:00:03Z");peer.getJSONObject("fields").put("type",FirebaseRest.value(8)).put("updatedAt",new org.json.JSONObject().put("timestampValue","2026-10-31T12:00:03Z"));
  OnlineSession delta=cachedSession(activity,backend,invitation,directory);
  try{delta.syncVisible(true);check(backend.returnedDocuments==documents+1&&backend.blockQueries==queries+1,"offline peer edit downloads only its single changed document");check(delta.world.get(10,30,0)==8&&delta.world.get(10,30,10)==7,"delta join keeps cached constructions and overlays the newer peer edit");
   org.json.JSONObject query=backend.queries.get(queries);check(query.getString("readTime").equals(backend.snapshotTime)&&query.getJSONObject("structuredQuery").getJSONObject("where").getJSONObject("fieldFilter").getJSONObject("value").getString("timestampValue").equals("2026-10-31T12:00:02Z"),"rejoin uses completed cached watermark and current consistent snapshot");
  }finally{finishCache(delta);}
  // Corrupt region zero, then fail its second page: neither partial data nor a new watermark may become a checkpoint.
  OnlineRegionCache cache=new OnlineRegionCache(directory,invitation.id,123,2);java.nio.file.Files.write(cache.file(0).toPath(),new byte[]{1,2,3});cache.close();
  backend.failQueryRequest=backend.queryRequests+2;OnlineSession interrupted=cachedSession(activity,backend,invitation,directory);
  try{boolean failed=false;try{interrupted.syncVisible(true);}catch(IOException expected){failed=true;}
   check(failed&&!interrupted.regions.get(0).complete&&interrupted.regions.get(0).watermark.isEmpty()&&interrupted.regionCache.load(0)==null,"failed pagination never persists a partial base or watermark");
   backend.failQueryRequest=-1;interrupted.syncVisible(true);check(interrupted.world.get(10,30,0)==8&&interrupted.world.get(10,30,10)==7,"retry after corrupt cache and failed page restores full world");
  }finally{finishCache(interrupted);java.io.File[] files=directory.listFiles();if(files!=null)for(java.io.File file:files)file.delete();directory.delete();}
  System.out.println("PERSISTENT CACHE: 3000 cached region documents -> 0 unchanged / 1 offline peer edit; interrupted pagination safely retried");
 }
 void testActiveSyncBudget(MainActivity activity,GameView game)throws Exception{
  SyncBackend backend=new SyncBackend();FirebaseRest rest=new FirebaseRest(activity,backend);rest.uid="fixture-parent";rest.token="fixture-token";rest.expires=System.currentTimeMillis()+3600000;
  OnlineSession session=new OnlineSession(activity,rest,new OnlineWorld(OnlineWorld.randomId(),OnlineWorld.randomId()),"Test",new OnlineSession.Listener(){public void loaded(World w,String n){}public void problem(String text,boolean fatal){}});
  try{
   session.world=World.onlineSpace(123,2);session.side=2;session.px=48.5f;session.py=35;session.pz=48.5f;session.loading=false;session.healthy=true;session.inventory.chapter=7;session.inventoryVersion="2026-10-31T12:00:00Z";
   for(int id=0;id<4;id++){OnlineSession.Region region=new OnlineSession.Region(id);region.generated=true;region.revision=0;session.regions.put(id,region);}
   // 180 moving cycles, two edits per cycle. Force only the first heartbeat due;
   // block actions themselves still execute immediately, with no batching timer.
   long legacyBytes=0,candidateBytes=0;
   for(int cycle=0;cycle<180;cycle++){
    backend.snapshotTime=java.time.Instant.parse("2026-10-31T12:00:02Z").plusSeconds(cycle*5L).toString();
    session.lastHeartbeat=0;
    for(int edit=0;edit<2;edit++){
     final int x=10+cycle%60,z=10+(cycle/60)*2+edit;
     onGl(game,()->session.world.set(x,30,z,7));session.edit(x,30,z,0);
     session.worker.submit(()->{}).get(10,TimeUnit.SECONDS);onGl(game,()->{});
     org.json.JSONObject actual=backend.commits.get(backend.commits.size()-1),legacy=new org.json.JSONObject(actual.toString());
     org.json.JSONObject inventoryWrite=legacy.getJSONArray("writes").getJSONObject(1);
     String lastBlock=inventoryWrite.getJSONObject("update").getJSONObject("fields").getJSONObject("lastBlock").getString("stringValue");
     inventoryWrite.remove("updateMask");inventoryWrite.getJSONObject("update").put("fields",session.inventoryFields(session.inventory,lastBlock));
     candidateBytes+=actual.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
     legacyBytes+=legacy.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
    }
    session.poll();
   }
   check(candidateBytes<legacyBytes,"masked inventory updates reduce actual edit request bytes without changing the number or timing of commits");
   Bundle budget=new Bundle();budget.putLong("inventoryRequestBytesBefore",legacyBytes);budget.putLong("inventoryRequestBytesAfter",candidateBytes);budget.putInt("immediateEditCommits",360);sendStatus(1,budget);
   int oldDocumentWrites=180*(2*3+1),oldBlockQueries=180;
   check(backend.documentWrites==1080&&backend.mergedPositions==180,"actual active-session writes merge all 180 due positions into edit commits");
   check((oldDocumentWrites-backend.documentWrites)*100/oldDocumentWrites>=14,"two edits per moving cycle save at least fourteen percent of document writes compared with 0.8.2");
   check(backend.blockQueries==0&&oldBlockQueries==180&&backend.inventoryReads==0,"confirmed own edits do not trigger block queries or inventory reloads");
   String completedOwnSnapshot=backend.snapshotTime;
   check(session.regions.get(0).watermark.equals(completedOwnSnapshot),"own-only snapshot advances the complete watermark without a block download");
   check(session.inventory.inventory[7]==360,"every individual successful edit receives its material without a batching delay");
   backend.revision++;session.poll();onGl(game,()->{});
   check(backend.blockQueries==1&&session.world.get(10,30,10)==7,"peer edit after an own-only interval is downloaded in the next unchanged five-second poll");
   check(backend.queries.get(0).getJSONObject("structuredQuery").getJSONObject("where").getJSONObject("fieldFilter").getJSONObject("value").getString("timestampValue").equals(completedOwnSnapshot),"peer edit query starts after the latest proven own-only snapshot, not before the player's entire construction history");
   // An unknown commit must not count as a confirmed local revision or heartbeat.
   long own=session.regions.get(0).ownChanges;session.lastHeartbeat=0;long last=session.lastHeartbeat;
   backend.status=503;session.edit(10,30,10,0);session.worker.submit(()->{}).get(10,TimeUnit.SECONDS);
   check(session.regions.get(0).ownChanges==own&&session.lastHeartbeat==last&&session.inventoryUncertain,"failed/ambiguous commits never suppress heartbeat or peer reconciliation");
   System.out.println("ACTIVE SYNC BUDGET: writes "+oldDocumentWrites+" -> "+backend.documentWrites+"; own-only block queries "+oldBlockQueries+" -> 0");
  }finally{session.close();}
 }
 void testOnlineStreaming(MainActivity activity,GameView game)throws Exception{
  World original=activity.world;android.util.AtomicFile oldFile=activity.file;OnlineController previous=activity.online;
  World wide=World.onlineSpace(7412,2);for(int i=0;i<4;i++)OnlineInventory.install(wide,OnlineTerrain.region(7412,i,2),i,2);
  for(int x=89;x<=105;x++)for(int z=40;z<=57;z++){wide.set(x,32,z,3);for(int y=33;y<=40;y++)wide.set(x,y,z,0);}
  wide.x=94.5f;wide.y=34.6f;wide.z=48.5f;wide.yaw=-(float)Math.PI/2;wide.pitch=0;
  FirebaseRest rest=new FirebaseRest(activity);rest.uid="test-owner";
  OnlineController controller=new OnlineController(activity);OnlineSession session=new OnlineSession(activity,rest,new OnlineWorld(OnlineWorld.randomId(),OnlineWorld.randomId()),"Test",new OnlineSession.Listener(){public void loaded(World w,String n){}public void problem(String text,boolean fatal){}});
  controller.session=session;session.world=wide;session.side=2;session.owner=rest.uid;session.name="Streaming-Test";session.loading=false;session.healthy=true;session.readyRegions=new java.util.HashSet<>(java.util.Arrays.asList(0,1,2,3));session.inventory.chapter=7;session.inventory.inventory[2]=5;OnlineInventory.apply(wide.progress,session.inventory);
  session.players=java.util.Collections.singletonList(new OnlineSession.Player("test-peer",FirebaseRest.fields("name","Mitspieler","sector",1,"x",3.5,"y",34.6,"z",48.5,"yaw",Math.PI/2,"banned",false)));
  try{
   runOnMainSync(()->{activity.handler.removeCallbacks(activity.autosave);activity.file=null;activity.paused=true;activity.online=controller;activity.hideHome();});
   onGl(game,()->{game.replace(wide);activity.world=wide;});runOnMainSync(()->activity.paused=false);Thread.sleep(500);
   check(!game.world.flying&&game.world.story,"online resource mode starts walking");check(game.renderer.meshCols==12&&game.renderer.meshRows==12,"renderer covers the full continuous online world");
   check(!game.renderer.playerLabels.isEmpty(),"player across the former sector seam is rendered with name");
   runOnMainSync(()->game.setPlayerHints(false));onGlAfterFrame(game,()->{});check(game.renderer.playerLabels.isEmpty()&&!game.renderer.avatarPositions.isEmpty(),"hidden name tags do not hide the player avatar");
   runOnMainSync(controller::players);waitForIdleSync();android.view.accessibility.AccessibilityNodeInfo roster=null;for(int i=0;i<60;i++){roster=getUiAutomation().getRootInActiveWindow();if(roster!=null&&!roster.findAccessibilityNodeInfosByText("Mitspieler").isEmpty()&&!roster.findAccessibilityNodeInfosByText("Zurück").isEmpty())break;Thread.sleep(50);}check(roster!=null&&!roster.findAccessibilityNodeInfosByText("Mitspieler").isEmpty()&&!roster.findAccessibilityNodeInfosByText("Zurück").isEmpty()&&roster.findAccessibilityNodeInfosByText("99 / 48").isEmpty(),"hidden display hints omit player coordinates from the roster");clickText("Zurück");
   runOnMainSync(()->game.setPlayerHints(true));onGlAfterFrame(game,()->{});check(!game.renderer.playerLabels.isEmpty(),"name tags can be enabled again without rejoining");
   android.graphics.Bitmap image=smallScreenshot();if(image!=null){emitScreenshot(image,"onlineScreenshot");image.recycle();}
   onGl(game,()->game.forward=1);for(int i=0;i<100&&wide.x<97.5f;i++)Thread.sleep(100);onGl(game,()->game.forward=0);
   check(game.world==wide&&wide.x>96&&wide.x<105,"walking crosses the old boundary without world replacement or teleport");
   check(session.sector==1&&wide.progress.inventory[2]==5,"streaming preserves player inventory and tracks continuous position");
   String oldToken=rest.token;rest.token="eyJtestHeader.testPayload.testSignature";
   FirebaseRest.Failure quota=rest.failure(429,"Firestore","Blockänderungen lesen","{\"error\":{\"status\":\"RESOURCE_EXHAUSTED\",\"message\":\"Read quota exceeded key="+rest.key+" token="+rest.token+"\",\"details\":[{\"reason\":\"RATE_LIMIT_EXCEEDED\",\"metadata\":{\"quota_metric\":\"document/read_count\"}}]}}");
   check(quota.status==429&&quota.serverStatus.equals("RESOURCE_EXHAUSTED")&&quota.detail.contains("document/read_count"),"diagnostics preserve service, status and quota metric");
   check(!quota.detail.contains(rest.key)&&!quota.detail.contains(rest.token),"diagnostics redact API key and authentication token");rest.token=oldToken;
   runOnMainSync(controller::diagnostics);clickText("Bericht kopieren");
   android.content.ClipboardManager clipboard=(android.content.ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
   String report=String.valueOf(clipboard.getPrimaryClip().getItemAt(0).getText());
   check(report.contains("HTTP 429")&&report.contains("RESOURCE_EXHAUSTED")&&!report.contains(rest.key),"diagnostic report copies useful errors without API keys");
   runOnMainSync(controller::workbench);clickText("Weiterbauen");check(!activity.paused,"online workbench returns to the same world");
   runOnMainSync(()->{
    WorldMap.Sheet map=game.map.new Sheet();
    map.save(null,new Atlas.Pin(0,100,48,1,1,"Bootssteg"));
    check(game.map.new Sheet().personal.size()==1&&wide.atlas.shared.isEmpty(),"private map marker survives reopening locally");
   });
   runOnMainSync(controller::menu);clickText("Weltkarte");clickText("Ich");clickText("Ziele");
   clickText("Mitspieler");clickText("Als Ziel");check(!activity.paused&&game.map.goal!=null,"select map destination");
   runOnMainSync(()->{game.showPlayerHints=false;check(game.map.route(wide,session)==null,"hide and seek cancels player navigation");game.showPlayerHints=true;});
   runOnMainSync(controller::menu);clickText("Entdeckerbuch");clickText("Wildtiere");clickText("Materialien");
   clickText("Geheimrezepte");clickText("Wechseln");clickText("Buch 2");
   check(game.book.slot==1,"switch personal book");
   runOnMainSync(()->check(game.map.new Sheet().personal.isEmpty(),"personal map follows profile"));
   runOnMainSync(()->game.book.collect(Discovery.bit(Discovery.RECIPES)));
   check(new DiscoveryBook(game).bits==game.book.bits,"restore local collection");
   clickText("Wechseln");clickText("Buch 1");
   check(game.book.slot==0,"restore first book");
   clickText("Zurück");check(!activity.paused,"return from book");
   runOnMainSync(()->{
    Kids.Landscape previews=activity.kids.new Landscape();
    previews.pick(2);check(previews.getChildCount()==4&&previews.getSelectedItemPosition()==2&&previews.getChildAt(2).isSelected(),"desert preview selection");
    android.widget.EditText suggested=new android.widget.EditText(activity);
    activity.kids.dice(suggested,Kids.WORLDS,true);
    check(suggested.length()>0,"world name without keyboard");
    boolean autoRead=activity.kids.automatic;
    activity.kids.beginReading();
    check(activity.kids.canStop(),"speech stop visible");
    activity.kids.stopButton.getContentView().performClick();
    check(!activity.kids.canStop()&&autoRead==activity.kids.automatic,"cancel keeps setting");
    for(int i=0;i<6;i++)check(activity.kids.art.icon("season"+i,42).getIntrinsicWidth()>0,"season picture");
    Kids speech=activity.kids;
    if(!speech.automatic)speech.toggle();
    speech.beginReading();
    speech.hint("Vorgemerkter Hinweis");
    speech.toggle();
    check(!speech.canStop()&&!speech.automatic&&!activity.getSharedPreferences("play-settings",0).getBoolean("readHints",true),"disable stops and persists");
    new PlaygroundMenu(new PlayMenu(game)).say("Spielgerät");
    new HomeControls(new PlayMenu(game)).error("Wohnen");
    previews.getChildAt(1).performClick();
    check(!speech.canStop(),"game feedback respects silent mode");
    if(autoRead)speech.toggle();
    for(int i=0;i<12;i++)check(activity.kids.art.icon("fun"+i,42).getIntrinsicWidth()>0,"playground picture");
    for(String symbol:new String[]{"village","person2","trade6","stopSpeech","treasure","clue5","site4","prize1","heart","star","paw","train","coach","freight","truck","wheel","anchor","helicopter","plane","airship","rocket"})check(activity.kids.art.icon(symbol,42).getIntrinsicWidth()>0,"transport picture");
    for(int i=0;i<Furniture.NAMES.length;i++)check(activity.kids.art.icon("room"+i,42).getIntrinsicWidth()>0,"room picture");
    for(int i=0;i<=Habitats.CHAMELEON;i++)check(activity.kids.art.icon("animal"+i,42).getIntrinsicWidth()>0,"animal picture");
   });
   runOnMainSync(controller::menu);clickText("Mein Zoo");clickText("Wie bekomme ich Tierbabys?");clickText("Hund");clickText("Zurück");clickText("Zurück");clickText("Tier einsetzen");clickText("Zurück");clickText("Zurück zum Spiel");
   check(!activity.paused,"zoo collection returns to play");
   runOnMainSync(controller::menu);clickText("Hilfe und Einstellungen");clickText("Flugschule");
   clickText("Rakete");clickText("Flugschule");clickText("Ballon und Luftschiff");clickText("Flugschule");clickText("Hubschrauber");clickText("Zum Spiel");
   check(!activity.paused,"flight school returns to play");
   runOnMainSync(controller::menu);clickText("Spiel und Spaß");clickText("Bearbeiten");clickText("Erstes Spielgerät bauen");clickText("Zurück");clickText("Zurück zum Spiel");
   runOnMainSync(controller::menu);clickText("Bauwerkzeuge");clickText("Zurück zum Spiel");
   check(!activity.paused,"tools return to the same world");
   runOnMainSync(controller::menu);clickText("Hilfe und Einstellungen");clickText("Online-Welt löschen");clickText("Abbrechen");check(activity.online==controller&&game.world==wide&&!activity.busy,"canceling owner deletion leaves online world and inventory intact");
   session.owner="another-owner";runOnMainSync(controller::menu);clickText("Hilfe und Einstellungen");
   android.view.accessibility.AccessibilityNodeInfo menu=getUiAutomation().getRootInActiveWindow();check(menu==null||menu.findAccessibilityNodeInfosByText("Online-Welt löschen").isEmpty(),"non-owner has no online delete action");clickText("Zurück zum Menü");clickText("Weiterbauen");session.owner=rest.uid;
  }finally{
   session.close();runOnMainSync(()->activity.paused=true);onGl(game,()->{game.replace(original);activity.world=original;});runOnMainSync(()->{activity.online=previous;activity.file=oldFile;activity.paused=false;activity.handler.postDelayed(activity.autosave,30000);});
  }
 }
 void testHomeAndDeletion(MainActivity activity,GameView game)throws Exception{
  String original=activity.active.id;int initial=activity.library.list().size();runOnMainSync(activity::showHome);check(activity.homeVisible&&activity.paused,"main menu pauses the world");waitForIdleSync();Thread.sleep(250);
  android.graphics.Bitmap homeImage=smallScreenshot();if(homeImage!=null){emitScreenshot(homeImage,"homeScreenshot");homeImage.recycle();}
  clickText("Über meiCraft");clickText("Zurück");check(activity.homeVisible&&activity.paused,"closing About returns to the paused home screen");
  clickText("Steuerung");clickText("Verstanden");check(activity.paused,"closing help does not run the world behind the home screen");
  String firebaseUid=activity.getSharedPreferences("firebase-user",0).getString("uid","");
  clickText("Gemeinsam bauen");clickText("Neue Online-Welt");clickText("Abbrechen");
  check(activity.homeVisible&&activity.active.id.equals(original)&&activity.online.session==null,"canceling online creation preserves local world");
  clickText("Gemeinsam bauen");clickText("Beitreten / Öffnen");clickText("Zurück");
  check(firebaseUid.equals(activity.getSharedPreferences("firebase-user",0).getString("uid","")),"browsing online lobby does not create an anonymous account");
  SavedWorld temporary=activity.library.importCopy("Löschtest",game.world.encode());
  deleteViaUi(activity,"Löschtest",false);check(worldExists(activity.library,temporary.id),"canceling delete retains the world");
  deleteViaUi(activity,"Löschtest",true);check(!worldExists(activity.library,temporary.id)&&!activity.library.file(temporary).getBaseFile().exists(),"confirmed inactive world deletion removes metadata and snapshot");
  check(activity.active.id.equals(original)&&activity.library.list().size()==initial,"deleting another world preserves the current world and all neighbors");
  runOnMainSync(activity::newWorld);field("Weltname","Aktive Löschwelt");field("Seed","8754");clickText("Welt erstellen");awaitWorld(activity,"Aktive Löschwelt");SavedWorld activeDeleted=activity.active;
  deleteViaUi(activity,"Aktive Löschwelt",true);check(activity.homeVisible&&activity.paused&&activity.active!=null&&!activity.active.id.equals(activeDeleted.id),"active deletion returns home with a different selected world");
  runOnMainSync(activity::save);activity.disk.submit(()->{}).get(30,TimeUnit.SECONDS);check(!activity.library.file(activeDeleted).getBaseFile().exists()&&!worldExists(new WorldLibrary(activity.getFilesDir()),activeDeleted.id),"later autosaves cannot resurrect a deleted active world");
  chooseWorld(activity,"Burg am See");check(activity.active.id.equals(original)&&activity.library.list().size()==initial,"world selection still works after active and inactive deletion");
  File root=new File(activity.getCacheDir(),"isolated-delete-"+System.nanoTime());WorldLibrary isolated=new WorldLibrary(root);SavedWorld creative=SavedWorld.legacy(0),story=SavedWorld.legacy(1);
  byte[] snapshot=game.world.encode();WorldLibrary.write(isolated.file(creative),snapshot);isolated.describe(creative);WorldLibrary.write(new android.util.AtomicFile(new File(root,"world.mcworld.bak")),snapshot);
  SavedWorld backupSource=isolated.importCopy("Sicherungstest",snapshot);
  isolated.checkpoint(backupSource,System.currentTimeMillis());
  check(isolated.backups(backupSource).size()==1,"automatic snapshot");
  SavedWorld restoredCopy=isolated.restore(backupSource,0,isolated.date(backupSource,0));
  check(!restoredCopy.id.equals(backupSource.id)&&java.util.Arrays.equals(snapshot,isolated.file(restoredCopy).readFully()),"restore as independent copy");
  File emergency=new File(root,isolated.file(backupSource).getBaseFile().getName()+"-damaged-12345");
  java.nio.file.Files.write(emergency.toPath(),snapshot);
  check(isolated.emergencyDates(backupSource).equals(java.util.Collections.singletonList(12345L))&&isolated.emergencyDates(creative).isEmpty(),"old emergency files belong to just one world");
  SavedWorld recovered=isolated.recover(backupSource,12345);
  check(!recovered.id.equals(backupSource.id)&&java.util.Arrays.equals(snapshot,isolated.file(recovered).readFully()),"emergency restore makes an independent copy");
  isolated.delete(recovered);
  byte[] broken={31,-117,8};
  java.nio.file.Files.write(emergency.toPath(),broken);
  boolean refused=false;try{isolated.recover(backupSource,12345);}catch(IOException expected){refused=true;}
  check(refused&&java.util.Arrays.equals(broken,isolated.original(backupSource,12345))&&java.util.Arrays.equals(snapshot,isolated.file(backupSource).readFully()),"unreadable emergency file remains exportable without touching current save");
  isolated.delete(backupSource);isolated.delete(restoredCopy);
  check(!emergency.exists()&&isolated.emergencyDates(backupSource).isEmpty(),"deleted world cannot be recovered via emergency file");
  java.nio.file.Files.write(emergency.toPath(),snapshot);
  java.nio.file.Files.write(new File(root,"world.mcworld-damaged-777").toPath(),broken);
  java.nio.file.Files.write(new File(root,"story.mcworld-damaged-invalid").toPath(),broken);
  java.util.List<WorldLibrary.LostCopy> found=isolated.findLostCopies();
  check(found.size()==1&&found.get(0).id.equals(backupSource.id),"manual search excludes nondeleted and malformed files");
  SavedWorld rescued=isolated.restoreLost(found.get(0));
  check(!worldExists(isolated,backupSource.id)&&!rescued.id.equals(backupSource.id)&&java.util.Arrays.equals(snapshot,isolated.file(rescued).readFully()),"manual recovery preserves deletion and original bytes");
  isolated.delete(rescued);
  java.nio.file.Files.write(emergency.toPath(),broken);
  refused=false;try{isolated.restoreLost(found.get(0));}catch(IOException expected){refused=true;}
  check(refused&&java.util.Arrays.equals(broken,isolated.lostBytes(found.get(0))),"unreadable lost copy remains exportable");
  check(isolated.backups(backupSource).isEmpty()&&isolated.date(backupSource,0)==0,"cleanup backups");
  isolated.delete(creative);check(isolated.list().size()==1&&!isolated.file(creative).getBaseFile().exists()&&!new File(root,"world.mcworld.bak").exists(),"legacy deletion removes the default save and its backup");
  WorldLibrary.write(isolated.file(creative),snapshot);check(isolated.list().size()==1,"a stale default-world snapshot cannot recreate a deleted world");
  boolean rejected=false;try{isolated.read(creative);}catch(IOException e){rejected=true;}check(rejected,"deleted default world cannot be silently regenerated");
  isolated.delete(creative);isolated.delete(story);check(new WorldLibrary(root).list().isEmpty(),"deleting the last default world leaves an empty persistent library");
  SavedWorld fresh=isolated.importCopy("Neue Welt nach dem Löschen",snapshot);check(isolated.list().size()==1,"a fresh world can be imported into an empty library");isolated.delete(fresh);check(isolated.list().isEmpty(),"the last named world can also be deleted");
 }
 void testEmptyLibrary(MainActivity activity,GameView game,Bundle result,boolean reopened)throws Exception{
  if(!reopened){
   SavedWorld last=activity.active;activity.disk.submit(()->{try{for(SavedWorld entry:activity.library.list())if(!entry.id.equals(last.id))activity.library.delete(entry);}catch(IOException e){throw new java.io.UncheckedIOException(e);}}).get(30,TimeUnit.SECONDS);
   deleteViaUi(activity,last.name,true);
  }
  check(activity.homeVisible&&activity.paused&&activity.active==null&&activity.world==null&&game.world==null,"empty library remains at home without an active world");
  check(activity.library.list().isEmpty(),"deleted worlds do not reappear after restart");
  if(reopened){
   SavedWorld broken=SavedWorld.create("Unlesbar",0);
   byte[] truncated={31,-117,8};
   activity.library.describe(broken);WorldLibrary.write(activity.library.file(broken),truncated);
   runOnMainSync(()->{check(activity.loadInitial(broken)!=null,"startup reports unreadable save");activity.save();});
   activity.disk.submit(()->{}).get(30,TimeUnit.SECONDS);
   check(activity.file==null&&activity.active==null&&activity.world==null&&java.util.Arrays.equals(truncated,activity.library.original(broken,0)),"failed startup leaves autosave detached and original intact");
   activity.library.delete(broken);
   File oldStory=new File(activity.getFilesDir(),"story.mcworld-damaged-1024");
   World damaged=World.fresh(4711,true);
   damaged.set(20,40,20,7);
   damaged.nature.source(20,40,20);
   byte[] originalStory=damaged.encode();
   java.nio.file.Files.write(oldStory.toPath(),originalStory);
   clickText("Welten verwalten");clickText("Notkopien suchen");clickText("Storywelt");clickText("Als Kopie öffnen");
   awaitWorld(activity,"Gerettete Storywelt");
   check(activity.world.seed==4711&&activity.world.story&&!worldExists(activity.library,"story")&&oldStory.exists(),"manual recovery of legacy story from empty menu");
   check(java.util.Arrays.equals(originalStory,java.nio.file.Files.readAllBytes(oldStory.toPath()))&&
     World.decode(activity.file.readFully()).get(20,40,20)==7,"stale flow cleared in new copy only, solid block and original file preserved");
   java.nio.file.Files.delete(oldStory.toPath());
   deleteViaUi(activity,"Gerettete Storywelt",true);
  }
  if(reopened){clickText("Neue Welt");field("Weltname","Neuanfang");field("Seed","12345");clickText("Welt erstellen");awaitWorld(activity,"Neuanfang");check(activity.library.list().size()==1,"new world creation works after deleting every world and restarting");}
  if(reopened)testMoonTravel(activity,game);
  result.putString("summary","PASS: "+checks+" empty library assertions");finish(Activity.RESULT_OK,result);
 }
 void awaitLocation(MainActivity a,boolean moon)throws Exception{
  for(int n=0;n<240&&(a.busy||a.world.moon!=moon);n++)Thread.sleep(50);
  check(!a.busy&&a.world.moon==moon&&a.game.world==a.world&&World.decode(a.file.readFully()).moon==moon,"screen and atomic save agree on destination");
 }
 void testMoonTravel(MainActivity a,GameView g)throws Exception{
  phase="moon journey";
  runOnMainSync(()->a.paused=true);
  onGl(g,()->{
   World w=g.world;
   for(int x=17;x<=23;x++)for(int z=17;z<=23;z++){
    for(int y=32;y<World.H;y++)w.set(x,y,z,0);
    w.set(x,31,z,7);
    if(Math.abs(x-20)<=1&&Math.abs(z-20)<=1){
     if(x!=20&&z!=20)w.set(x,32,z,Materials.COAL);
     w.set(x,33,z,9);
    }
   }
   w.set(20,33,21,Materials.EMBER);w.set(20,34,21,8);w.set(20,35,21,8);w.set(20,36,21,14);
   g.helm.save(w,null,Ships.scan(w,20,33,20,false,true,false,true));
   w.x=w.z=20.5f;w.y=35.61f;
  });
  runOnMainSync(()->PlayActions.ROCKET.run(g));clickText("Anzug anziehen");clickText("Zum Mond");
  runOnMainSync(()->a.paused=true);
  onGl(g,()->{
   World w=g.world;Ships.Hull h=w.ships.aboard(w);
   check(h!=null&&Float.isFinite(h.bow)&&h.until>g.art.now(),"travel mode selected");
   h.until=g.art.now()+6000;g.tick(.05f);
   check(g.helm.exterior==h,"outbound before transfer");
   h.until=g.art.now()+4000;g.tick(.05f);
  });
  awaitLocation(a,true);
  onGlAfterFrame(g,()->checkGl("moon sky and base"));
  onGl(g,()->{check(g.world.get(54,19,48)==9,"rover at base");g.world.set(25,34,25,8);});
  onGl(g,()->{
   World w=g.world;Moon.Site site=w.moonSites()[0];
   w.x=site.a(3,0)+.5f;w.z=site.c(3,0)+.5f;w.y=site.floor+2.61f;
   g.book.observe(w,.05f,null);
   check((g.book.lunarFinds()&1)!=0,"moon discovery in personal book");
  });
  onGlAfterFrame(g,()->checkGl("moon secret"));
  runOnMainSync(a::menu);clickText("Zur Heimat");awaitLocation(a,false);
  check(a.world.seed==12345&&a.world.get(20,33,21)==Materials.EMBER,"return to existing rocket");
  check(Moon.cross(World.decode(a.file.readFully())).get(25,34,25)==8,"moon builds persist after returning home");
 }
 void qrPreview(QrTransferActivity receiver,int orientation,int expectedRotation,String screenshot)throws Exception{
  runOnMainSync(()->receiver.setRequestedOrientation(orientation));
  boolean[] ready={false};
  for(int i=0;i<100&&!ready[0];i++){Thread.sleep(100);runOnMainSync(()->{
   QrPreview view=receiver.preview;
   if(view.bufferWidth<1||view.getHeight()<1||view.getDisplay()==null||view.getDisplay().getRotation()!=expectedRotation)return;
   int relative=view.relativeRotation();double aspect=relative%180==0?(double)view.bufferWidth/view.bufferHeight:(double)view.bufferHeight/view.bufferWidth;
   ready[0]=Math.abs((double)view.getWidth()/view.getHeight()-aspect)<.015&&receiver.camera!=null&&receiver.camera.imageCount>0;
  });}
  check(ready[0],"camera preview preserves the sensor aspect ratio in landscape orientation "+orientation);
  check(receiver.preview.getHolder().getSurface().isValid(),"rotating receiver keeps a valid automatic-orientation camera surface");
  runOnMainSync(()->receiver.preview.performClick());
  Thread.sleep(400);android.graphics.Bitmap previewImage=smallScreenshot();if(previewImage!=null){emitScreenshot(previewImage,screenshot);previewImage.recycle();}
 }
 void testQrTransfer(MainActivity activity,GameView game)throws Exception{
  int initial=activity.library.list().size();
  runOnMainSync(()->{synchronized(game.world){game.world.set(29,30,29,14);}});
  ActivityMonitor senderMonitor=addMonitor(QrTransferActivity.class.getName(),null,false);
  runOnMainSync(activity::showHome);clickText("Welt per QR teilen");clickText(activity.active.name);
  QrTransferActivity sender=(QrTransferActivity)waitForMonitorWithTimeout(senderMonitor,15000);removeMonitor(senderMonitor);
  check(sender!=null,"sharing menu opens the QR sender");
  for(int i=0;i<100;i++){boolean[] ready={false};runOnMainSync(()->ready[0]=sender.image.getDrawable()!=null);if(ready[0])break;Thread.sleep(100);}
  waitForIdleSync();clickText("Pause");check(sender.hold&&sender.frames.size()>1,"QR sequence can be paused");
  check(activity.paused,"world simulation stays paused during QR export");
  check(sender.getWindow().getAttributes().screenBrightness>.5f,"sender keeps the QR display bright");
  Thread.sleep(300);android.graphics.Bitmap optical=getUiAutomation().takeScreenshot();
  check(optical!=null,"sender screen can be captured for optical verification");
  int width=optical.getWidth(),height=optical.getHeight();int[] rgb=new int[width*height];optical.getPixels(rgb,0,width,0,0,width,height);byte[] luma=new byte[rgb.length];
  for(int i=0;i<rgb.length;i++){int pixel=rgb[i];luma[i]=(byte)((((pixel>>16)&255)*299+((pixel>>8)&255)*587+(pixel&255)*114)/1000);}
  String visible=QrCodec.decode(luma,width,height);check(visible!=null&&visible.startsWith(WorldTransfer.PREFIX+":"),"actual sender screenshot decodes as a world fragment");
  emitScreenshot(optical,"qrScreenshot");optical.recycle();
  java.util.List<String> frames=new java.util.ArrayList<>(sender.frames);
  clickText("Langsamer");check(sender.delay==1200,"sender offers slower scanning speed");
  clickText("Zurück");waitForIdleSync();
  check(activity.homeVisible&&activity.paused,"canceling QR export returns to the paused home screen");
  ActivityMonitor receiverMonitor=addMonitor(QrTransferActivity.class.getName(),null,false);
  clickText("Welt per QR empfangen");
  QrTransferActivity receiver=(QrTransferActivity)waitForMonitorWithTimeout(receiverMonitor,15000);removeMonitor(receiverMonitor);
  check(receiver!=null,"receiving menu opens the QR camera");
  for(int i=0;i<100;i++){boolean[] ready={false};runOnMainSync(()->ready[0]=receiver.camera!=null&&receiver.camera.imageCount>0);if(ready[0])break;Thread.sleep(100);}
  QrCamera[] opened={null};runOnMainSync(()->opened[0]=receiver.camera);
  check(opened[0]!=null&&opened[0].imageCount>0,"real Camera2 preview delivers images in airplane mode");
  qrPreview(receiver,android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,android.view.Surface.ROTATION_270,"qrReceiverReverseScreenshot");
  qrPreview(receiver,android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,android.view.Surface.ROTATION_90,"qrReceiverScreenshot");
  receiver.acceptFrame(visible);receiver.worker.submit(()->{}).get(30,TimeUnit.SECONDS);waitForIdleSync();
  check(receiver.collector.received()==1,"optically decoded screenshot enters receiver progress");
  receiver.acceptFrame(visible);receiver.acceptFrame("not a world code");receiver.worker.submit(()->{}).get(30,TimeUnit.SECONDS);
  check(receiver.collector.received()==1&&activity.library.list().size()==initial,"duplicates and unrelated QR codes cannot import a partial world");
  try(InputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand("input keyevent KEYCODE_HOME"))){byte[] bytes=new byte[512];while(in.read(bytes)!=-1){}}
  for(int i=0;i<60&&!opened[0].closed();i++)Thread.sleep(100);
  check(opened[0].closed(),"camera closes when the receiving Activity enters the background");
  // Reordering an existing Activity does not create one: startActivitySync would wait forever.
  runOnMainSync(()->activity.startActivity(new Intent(activity,QrTransferActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
  for(int i=0;i<100&&!receiver.resumed;i++)Thread.sleep(100);waitForIdleSync();
  check(receiver.resumed&&receiver.collector.received()==1,"returning to receiver preserves partial QR progress");
  java.util.Collections.reverse(frames);
  for(String text:frames){
   com.google.zxing.common.BitMatrix matrix=QrCodec.encode(text);int side=matrix.getWidth()*3;byte[] pixels=new byte[side*side];
   for(int y=0;y<side;y++)for(int x=0;x<side;x++)pixels[y*side+x]=(byte)(matrix.get(x/3,y/3)?0:255);
   int row=side+23;java.nio.ByteBuffer plane=java.nio.ByteBuffer.allocateDirect(row*(side-1)+side);
   for(int y=0;y<side;y++)for(int x=0;x<side;x++)plane.put(y*row+x,pixels[y*side+x]);
   String decoded=QrCodec.decode(QrCameraFrame.luma(plane,side,side,row,1),side,side);check(text.equals(decoded),"QR fragment decodes from a padded camera Y plane on Android");receiver.acceptFrame(decoded);
  }
  receiver.worker.submit(()->{}).get(30,TimeUnit.SECONDS);waitForIdleSync();
  check(receiver.finishedScan&&receiver.incoming!=null,"all optical fragments produce a verified world preview");
  check(receiver.camera==null,"camera closes automatically after receiving the complete world");
  check(activity.library.list().size()==initial,"complete scan waits for explicit import before writing a world");
  field("Name der Weltkopie","QR Burg");clickText("Als neue Welt importieren");awaitWorld(activity,"QR Burg");
  check(game.world.get(29,30,29)==14,"imported copy contains the sender's edited block");
  check(activity.library.list().size()==initial+1,"QR import creates an extra world without replacing old entries");
  String first=activity.active.id;SavedWorld second=activity.library.importCopy("QR Burg",receiver.incoming.worldBytes);
  check(!second.id.equals(first)&&second.name.equals("QR Burg (2)"),"duplicate world names get distinct copies and safe names");
  check(activity.library.read(second).get(29,30,29)==14&&activity.library.read(activity.library.entry(first)).get(29,30,29)==14,"both imported copies remain readable");
  check(World.decode(activity.slotFile(0).readFully()).get(30,30,30)==11,"QR import preserves original creative world");
 }
 void field(String label,String value)throws Exception{
  for(int attempt=0;attempt<40;attempt++){
   android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
   android.view.accessibility.AccessibilityNodeInfo input=findField(root,label);
   if(input!=null){Bundle args=new Bundle();args.putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);check(input.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT,args),"text entered into "+label);waitForIdleSync();return;}
   Thread.sleep(100);
  }
  throw new AssertionError("Field not found: "+label);
 }
 android.view.accessibility.AccessibilityNodeInfo findField(android.view.accessibility.AccessibilityNodeInfo node,String label){
  if(node==null)return null;if(label.contentEquals(node.getContentDescription()==null?"":node.getContentDescription()))return node;
  for(int i=0;i<node.getChildCount();i++){android.view.accessibility.AccessibilityNodeInfo child=findField(node.getChild(i),label);if(child!=null)return child;}return null;
 }
 void awaitWorld(MainActivity activity,String name)throws Exception{
  for(int i=0;i<160&&(activity.busy||activity.paused||!activity.active.name.equals(name));i++)Thread.sleep(50);
  check(!activity.busy&&!activity.paused&&activity.active.name.equals(name),"world loaded: "+name);
 }
 void chooseWorld(MainActivity activity,String name)throws Exception{
  runOnMainSync(activity::showHome);clickText("Welten verwalten");clickText(name);clickText("Spielen");awaitWorld(activity,name);
 }
 void testWorldLibrary(MainActivity activity,GameView game)throws Exception{
  runOnMainSync(()->activity.switchMode(0));awaitSlot(activity,0);
  check(game.world.get(30,30,30)==11,"legacy creative world is preserved before creating worlds");
  runOnMainSync(activity::showHome);clickText("Neue Welt");field("Weltname","Burg");field("Seed","445566");clickText("Welt erstellen");awaitWorld(activity,"Burg");
  String castle=activity.active.id;check(!castle.equals("creative")&&activity.slot==0&&game.world.seed==445566,"new named creative world uses a separate ID and seed");
  runOnMainSync(()->{activity.paused=true;synchronized(game.world){game.world.set(30,35,30,7);game.world.selected=7;}activity.paused=false;activity.renameWorld();});field("Weltname","Burg am See");clickText("Umbenennen");awaitWorld(activity,"Burg am See");
  check(activity.active.id.equals(castle),"renaming preserves the world file identity");
  runOnMainSync(activity::newWorld);field("Weltname","Testfeld");field("Seed","998877");clickText("Welt erstellen");awaitWorld(activity,"Testfeld");
  check(!activity.active.id.equals(castle)&&game.world.seed==998877,"second creative world does not replace the first");
  runOnMainSync(()->{synchronized(game.world){game.world.set(30,35,30,9);}});
  chooseWorld(activity,"Meine Kreativwelt");check(game.world.get(30,30,30)==11,"legacy world loads from the world list");
  chooseWorld(activity,"Burg am See");check(game.world.get(30,35,30)==7&&game.world.selected==7,"first creative world restores its blocks and selected material");
  chooseWorld(activity,"Testfeld");check(game.world.get(30,35,30)==9,"second creative world has independent block edits");
  chooseWorld(activity,"Meine Storywelt");check(game.world.story&&game.world.progress.inventory[9]==4,"creative world management preserves existing Story inventory");
  chooseWorld(activity,"Burg am See");check(activity.library.list().size()==6,"legacy worlds, two QR copies and two new worlds are listed");
  runOnMainSync(activity::save);activity.disk.submit(()->{}).get(30,TimeUnit.SECONDS);
  check(new WorldLibrary(activity.getFilesDir()).entry(castle).name.equals("Burg am See"),"renamed metadata persists independently of Activity memory");
  // Failure to load must keep the current world and must not create an empty replacement.
  SavedWorld missing=SavedWorld.create("Nicht vorhanden",0);runOnMainSync(()->activity.openWorld(missing,null));
  for(int i=0;i<100&&activity.busy;i++)Thread.sleep(50);
  check(!activity.busy&&activity.active.id.equals(castle)&&game.world.get(30,35,30)==7,"failed loading keeps the open world intact");
  check(!activity.library.file(missing).getBaseFile().exists(),"failed loading does not create an empty save");
  clickText("Zurück");waitForIdleSync();
 }
 void testReopened(MainActivity activity,GameView game,Bundle result)throws Exception{
   check(activity.active.name.equals("Burg am See")&&game.world.seed==445566,"process restart reopens the last selected named world");
   check(game.world.get(30,35,30)==7&&game.world.selected==7,"named world block edits survive a full process restart");
   check(activity.library.list().size()==6,"all world entries including QR imports survive process restart");
   for(SavedWorld entry:activity.library.list())if(entry.name.startsWith("QR Burg"))check(activity.library.read(entry).get(29,30,29)==14,"QR-imported blocks survive a full process restart");
   check(activity.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE,"restart stays in landscape with portrait device lock");
   runOnMainSync(activity::showWorlds);Thread.sleep(800);waitForIdleSync();android.graphics.Bitmap worlds=smallScreenshot();if(worlds!=null){emitScreenshot(worlds,"worldsScreenshot");worlds.recycle();}clickText("Zurück");
   result.putString("summary","PASS: "+checks+" world restart assertions");finish(Activity.RESULT_OK,result);
 }
 void systemBack()throws Exception{
  try(InputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand("input keyevent KEYCODE_BACK"))){byte[] data=new byte[512];while(in.read(data)!=-1){}}
  waitForIdleSync();
 }
 boolean focused(MainActivity activity){boolean[] value={false};runOnMainSync(()->value[0]=activity.hasWindowFocus());return value[0];}
 void orient(MainActivity activity,GameView game,int orientation,float width)throws Exception{
  runOnMainSync(()->activity.setRequestedOrientation(orientation));boolean[] ready={false};for(int attempt=0;attempt<40&&!ready[0];attempt++){Thread.sleep(100);runOnMainSync(()->{game.hud.layoutHud();ready[0]=game.hud.designW==width;});}check(ready[0],"responsive controls match requested orientation "+orientation);
  // Window layout precedes the compositor finishing its rotation animation.
  Thread.sleep(1200);waitForIdleSync();
 }
 void emitScreenshot(android.graphics.Bitmap screenshot,String name){
  ByteArrayOutputStream image=new ByteArrayOutputStream();screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,image);String encoded=android.util.Base64.encodeToString(image.toByteArray(),android.util.Base64.NO_WRAP);
  for(int start=0;start<encoded.length();start+=16000){Bundle chunk=new Bundle();chunk.putString(name+"Chunk",encoded.substring(start,Math.min(encoded.length(),start+16000)));sendStatus(1,chunk);}
 }
 android.graphics.Bitmap smallScreenshot(){
  android.graphics.Bitmap source=getUiAutomation().takeScreenshot();if(source==null)return null;int edge=Math.max(source.getWidth(),source.getHeight());if(edge<=640)return source;android.graphics.Bitmap scaled=android.graphics.Bitmap.createScaledBitmap(source,Math.max(1,source.getWidth()*640/edge),Math.max(1,source.getHeight()*640/edge),true);source.recycle();return scaled;
 }
 @Override public void onCreate(Bundle args){super.onCreate(args);phase=args==null?"full":args.getString("phase","full");start();}
 void prepareGate(Context context){
  SharedPreferences gate=context.getSharedPreferences("access-tests",0);
  gate.edit().clear().commit();
  String device="1234567890ABCDEF";
  String closed="{\"revision\":2,\"locked\":true,\"testers\":[]}";
  String open="{\"revision\":1,\"locked\":false,\"testers\":[]}";
  check(!AccessGate.accept(gate,device,null)&&!gate.getBoolean("blocked",false),"first offline launch");
  check(AccessGate.accept(gate,device,closed)&&gate.getBoolean("blocked",false),"central pause");
  for(String invalid:new String[]{null,open,closed.replace("true","false"),"{}",closed.replace("true","null"),open.replace("1","3").replace("[]","[1]")})
   check(!AccessGate.accept(gate,device,invalid)&&gate.getBoolean("blocked",false),"keep cached pause");
  String allowed=closed.replace("2","3").replace("[]","[\""+device+"\"]");
  check(AccessGate.accept(gate,device,allowed)&&!gate.getBoolean("blocked",true),"tester allowed");
  check(AccessGate.accept(gate,device,closed.replace("2","4"))&&gate.getBoolean("blocked",false),"tester revoked");
  check(AccessGate.accept(gate,device,open.replace("1","5"))&&!gate.getBoolean("blocked",true),"reopened");
  context.getSharedPreferences("test-access",0).edit().clear().commit();
  AccessGate.source=()->closed;
 }
 void verifyGate(MainActivity activity)throws Exception{
  for(int wait=0;wait<100&&!activity.access.blocked;wait++)Thread.sleep(50);
  check(activity.access.blocked&&activity.paused,"launch paused by gate");
  AccessGate.source=()->"{\"revision\":5,\"locked\":false,\"testers\":[]}";
  runOnMainSync(activity.access::resume);
  for(int wait=0;wait<100&&activity.access.blocked;wait++)Thread.sleep(50);
  check(!activity.access.blocked,"unlock without restart");
 }
 @Override public void onStart(){Bundle result=new Bundle();try{
  Context context=getTargetContext();context.getSharedPreferences("MainActivity",0).edit().putBoolean("introduced",true).commit();
  // The upgrade seed runs against the original 0.2.0 APK.
  if(!"seed".equals(phase))prepareGate(context);
  MainActivity activity=(MainActivity)startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
  if(!"seed".equals(phase))verifyGate(activity);
  Thread.sleep(1800);
  if(!"seed".equals(phase)){check(activity.homeVisible&&activity.paused,"launch opens the paused main menu");if(activity.world!=null)runOnMainSync(activity::resumeFromHome);}
  GameView game=activity.game;
  if("empty-seed".equals(phase)||"empty-reopen".equals(phase)){testEmptyLibrary(activity,game,result,"empty-reopen".equals(phase));return;}
  if("worlds-reopen".equals(phase)){testReopened(activity,game,result);return;}
  if("seed".equals(phase)){
   runOnMainSync(()->activity.paused=true);
   File candidate=new File(context.getCacheDir(),"update.apk");try(InputStream in=getContext().getAssets().open("current.apk");FileOutputStream out=new FileOutputStream(candidate)){byte[] bytes=new byte[8192];int n;while((n=in.read(bytes))!=-1)out.write(bytes,0,n);}
   android.content.pm.PackageInfo archive=context.getPackageManager().getPackageArchiveInfo(candidate.getAbsolutePath(),0);
   UpdateInfo info=new UpdateInfo((int)UpdateController.versionCode(archive),archive.versionName,"https://github.com/pehab/MeiCraft/releases/download/v"+archive.versionName+"/meiCraft-"+archive.versionName+".apk",UpdateInfo.digest(candidate),candidate.length());
   activity.updates.verify(info,candidate);check(true,"valid newer APK identity, hash and signing certificate verified");
   boolean rejected=false;try{activity.updates.verify(new UpdateInfo(info.code+1,info.name,info.url,info.sha256,info.size),candidate);}catch(Exception e){rejected=true;}check(rejected,"wrong APK version rejected");
   android.net.Uri uri=android.net.Uri.parse("content://de.meiapps.meicraft.updates/update.apk");try(android.os.ParcelFileDescriptor fd=context.getContentResolver().openFileDescriptor(uri,"r")){check(fd.getStatSize()==info.size,"installer URI grants exact APK bytes");}
   rejected=false;try{context.getContentResolver().openFileDescriptor(uri,"w");}catch(Exception e){rejected=true;}check(rejected,"installer URI is read only");
   synchronized(game.world){game.world.set(30,30,30,11);game.world.selected=12;}
   World legacyStory=new World(7654321,true);legacyStory.set(31,30,30,7);
   try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"story.mcworld"))){out.write(legacyStory.encode());}
   activity.updates.prefs.edit().putBoolean("automatic",false).commit();runOnMainSync(activity::save);activity.disk.submit(()->{}).get(30,TimeUnit.SECONDS);
   result.putString("summary","PASS: "+checks+" update seed assertions");finish(Activity.RESULT_OK,result);return;
  }
  if("verify".equals(phase)){check(game.world.get(30,30,30)==11&&game.world.selected==12,"install -r preserves world and selected material");check(!activity.updates.prefs.getBoolean("automatic",true),"update preference persists across APK replacement");}
  check(activity.getRequestedOrientation()==android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,"manifest requests only landscape orientations");
  check(activity.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE,"launch is landscape even with portrait device lock");
  check(context.getApplicationInfo().category==android.content.pm.ApplicationInfo.CATEGORY_GAME,"game category preserves orientation support on large screens");
  check(World.decode(activity.slotFile(1).readFully()).get(31,30,30)==7,"existing 0.2.0 Story world is retained during upgrade");
  orient(activity,game,android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,960);
  testSwipeControl(activity,game);
  runOnMainSync(()->activity.paused=false);for(int attempt=0;attempt<30&&!focused(activity);attempt++)Thread.sleep(100);check(focused(activity),"game window has input focus before system back");systemBack();
  for(int attempt=0;attempt<30&&!activity.paused;attempt++)Thread.sleep(100);check(activity.paused,"system back opens game menu");for(int attempt=0;attempt<30&&focused(activity);attempt++)Thread.sleep(100);check(!focused(activity),"menu window receives focus before dismissal");
  systemBack();for(int attempt=0;attempt<30&&(activity.paused||!focused(activity));attempt++)Thread.sleep(100);check(!activity.paused&&focused(activity),"back dismisses menu without leaving game (paused="+activity.paused+", focused="+focused(activity)+")");
  runOnMainSync(()->activity.paused=true);
  CountDownLatch done=new CountDownLatch(1);Throwable[] failure=new Throwable[1];
  game.gl.queueEvent(()->{try{
   World w=game.world;
   check(GLES20.glGetString(GLES20.GL_VERSION)!=null,"OpenGL context exists");check(GLES20.glGetError()==GLES20.GL_NO_ERROR,"rendering has no GL errors");
   synchronized(w){
    w.x=48.5f;w.y=34.5f;w.z=48.5f;w.yaw=0;w.pitch=0;w.flying=true;
    for(int x=44;x<=52;x++)for(int z=40;z<=52;z++)for(int y=31;y<=38;y++)w.set(x,y,z,0);
    w.set(48,34,45,7);game.renderer.dirty(48,45);
    check(w.ray(6)!=null,"crosshair reaches prepared block");

    game.forward=1;game.tick(.25f);game.forward=0;
    check(w.z<48.5f,"forward movement advances camera");
    w.z=48.5f;w.selected=9;
   }
  }catch(Throwable t){failure[0]=t;}finally{done.countDown();}});
  check(done.await(60,TimeUnit.SECONDS),"GL thread completed");if(failure[0]!=null)throw new AssertionError("GL smoke",failure[0]);
  runOnMainSync(()->activity.paused=false);tap(game,game.hud.mineX,game.hud.actionY);runOnMainSync(()->activity.paused=true);
  CountDownLatch editDone=new CountDownLatch(1);game.gl.queueEvent(()->{synchronized(game.world){try{check(game.world.get(48,34,45)==0,"break removes targeted block");game.world.set(48,34,44,3);}catch(Throwable t){failure[0]=t;}}editDone.countDown();});check(editDone.await(30,TimeUnit.SECONDS),"break queue completed");if(failure[0]!=null)throw new AssertionError(failure[0]);
  runOnMainSync(()->activity.paused=false);tap(game,game.hud.placeX,game.hud.actionY);runOnMainSync(()->activity.paused=true);CountDownLatch placeDone=new CountDownLatch(1);game.gl.queueEvent(()->{try{synchronized(game.world){check(game.world.get(48,34,45)==9,"place adds selected block adjacent to target");game.renderer.dirty(48,45);}}catch(Throwable t){failure[0]=t;}finally{placeDone.countDown();}});check(placeDone.await(30,TimeUnit.SECONDS),"place queue completed");if(failure[0]!=null)throw new AssertionError(failure[0]);
  runOnMainSync(()->{activity.paused=false;game.hud.bar.offset=0;game.hud.bar.reveal(9);});tap(game,game.hud.barX+248,game.hud.barY+25);runOnMainSync(()->activity.paused=true);check(game.world.selected==6,"stable scrollable hotbar touch selects visible material: "+game.world.selected+" offset "+game.hud.bar.offset);
  runOnMainSync(()->{activity.paused=false;game.hud.bar.reveal(1);game.world.selected=1;});
  for(int i=0;i<3;i++){
   stickEvent(game,android.view.MotionEvent.ACTION_DOWN,new int[]{7},new float[][]{{game.hud.barX+420,game.hud.barY+25}});
   stickEvent(game,android.view.MotionEvent.ACTION_MOVE,new int[]{7},new float[][]{{game.hud.barX+20,game.hud.barY+25}});
   stickEvent(game,android.view.MotionEvent.ACTION_UP,new int[]{7},new float[][]{{game.hud.barX+20,game.hud.barY+25}});
  }
  check(game.world.selected==1&&game.lookId==-1&&game.hud.bar.offset==game.hud.bar.max(),"drag reaches final materials without selecting or taking over camera input");
  tap(game,game.hud.barX+420,game.hud.barY+25);check(game.world.selected==World.NAMES.length-1,"last textured material selectable without reading a menu");
  runOnMainSync(()->{activity.paused=true;game.world.selected=6;game.hud.bar.reveal(6);});
  runOnMainSync(activity::save);activity.disk.submit(()->{}).get(30,TimeUnit.SECONDS);World saved=World.decode(activity.file.readFully());check(saved.get(48,34,45)==9,"edited block written to disk");check(saved.selected==6,"selected material written to disk");
  check(java.util.Arrays.asList(context.getPackageManager().getPackageInfo(context.getPackageName(),android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions).contains("android.permission.INTERNET"),"update permission present");
  runOnMainSync(()->{synchronized(game.world){World w=game.world;w.yaw=.55f;w.pitch=-.38f;w.y=26;w.x=48.5f;w.z=48.5f;}activity.paused=false;});
  testStory(activity,game);onGlAfterFrame(game,()->checkGl("after testStory"));
  testMechanicsEditor(activity,game);testPlayMode(activity,game);testArt(activity,game);testDrives(activity,game);
  testSurvival(activity,game);onGlAfterFrame(game,()->checkGl("after testSurvival"));
   testNature(activity,game);onGlAfterFrame(game,()->checkGl("after testNature"));
   testForge(activity,game);onGlAfterFrame(game,()->checkGl("after testForge"));
   testQrTransfer(activity,game);onGlAfterFrame(game,()->checkGl("after testQrTransfer"));
  Thread.sleep(1500);
  android.graphics.Bitmap screenshot=smallScreenshot();
  if(screenshot!=null){try(FileOutputStream out=context.openFileOutput("smoke.png",0)){screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}emitScreenshot(screenshot,"screenshot");screenshot.recycle();}
  orient(activity,game,android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,960);testSwipeControl(activity,game);
  orient(activity,game,android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,960);
  testWorldLibrary(activity,game);onGlAfterFrame(game,()->checkGl("after testWorldLibrary"));
  testRecentOnlineRemoval(activity);
  testTerrainAtlas(game);
  testResourceClues(game);
  testLightingEquivalence(game);
  testSyncRequests(activity,game);
  testActiveSyncBudget(activity,game);
  testPersistentRegionCache(activity);
  new OnlineV5Checks(this).run(activity,game);
  new RealtimeChecks(this).run(activity,game);
  new JournalChecks(this).run(activity,game);
  testOnlineStreaming(activity,game);
  testHomeAndDeletion(activity,game);
  android.graphics.Bitmap portrait=smallScreenshot();if(portrait!=null){emitScreenshot(portrait,"landscapeScreenshot");portrait.recycle();}
  result.putString("summary","PASS: "+checks+" Android assertions");finish(Activity.RESULT_OK,result);
 }catch(Throwable t){result.putString("error",android.util.Log.getStackTraceString(t));try{android.graphics.Bitmap failure=smallScreenshot();if(failure!=null){emitScreenshot(failure,"failureScreenshot");failure.recycle();}android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();if(root!=null)result.putString("activeWindowPackage",String.valueOf(root.getPackageName()));}catch(Exception ignored){}finish(Activity.RESULT_CANCELED,result);}}
}

