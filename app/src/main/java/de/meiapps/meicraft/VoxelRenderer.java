package de.meiapps.meicraft;

import android.opengl.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.nio.*;
import javax.microedition.khronos.opengles.GL10;
import javax.microedition.khronos.egl.EGLConfig;

final class VoxelRenderer implements GLSurfaceView.Renderer {
    // Glass uses view-dependent sky/ground color. Constant face shades identify the normal axis
    // without derivatives, extra vertex attributes or imprecise world-coordinate fractions.
    // Reuse glass blending for water. Attenuation is estimated at mesh build time
    // from the water column, then adjusted for the viewing angle in the shader.
    static final String WATER_SHADER=
        "float code=floor(-vLight+0.5);float axis=floor(code/16.0);"+
        "float depth=code-16.0*axis;"+
        "vec3 eye=uGlassEye-vWorld;vec3 dir=eye/max(length(eye),0.001);"+
        "float cosine=abs(axis<0.5?dir.y:(axis<1.5?dir.x:dir.z));"+
        "float rim=1.0-clamp(cosine,0.0,1.0);rim=rim*rim*rim;"+
        "float path=depth/max(0.42,cosine);"+
        "float murk=1.0-exp2(-0.15*path);"+
        "float reflection=0.035+0.68*rim;"+
        "vec3 tint=mix(vec3(0.19,0.69,0.79),vec3(0.035,0.24,0.41),murk);"+
        "c=mix(mix(c,tint*brightness,0.56),uFog,reflection);"+
        "alpha=mix(0.085+0.76*murk,0.98,reflection);";
    static final String FRAGMENT_SHADER="precision mediump float;uniform sampler2D uTex;uniform vec3 uFog;uniform float uAmbient;uniform float uGlassPass;uniform vec3 uGlassEye;uniform float uLiquidTime;uniform float uSeason;uniform vec4 uLamps[8];varying vec3 vWorld;varying vec2 vUv;varying float vLight;varying float vDistance;void main(){float brightness=uAmbient;if(uAmbient<1.0){for(int i=0;i<8;i++){brightness=max(brightness,uLamps[i].w*max(0.0,1.0-distance(vWorld,uLamps[i].xyz)/6.0));}}vec3 c=texture2D(uTex,vUv).rgb*(vLight<0.0?1.0:min(vLight,1.0))*(vLight>1.1?1.0:brightness);if(vLight>1.9)c=vec3(vUv,vLight-2.0);float tile=floor(vUv.x*64.0);if(uSeason>0.5&&vLight<1.9){if(tile==6.0){if(uSeason==1.0&&fract(dot(floor(vWorld),vec3(0.31,0.17,0.43)))<0.24)c=vec3(1.0,0.61,0.75)*brightness*vLight;else if(uSeason==2.0)c*=vec3(0.88,1.22,0.86);else if(uSeason==3.0)c=vec3(c.g*1.6,c.g*0.68,c.r*0.39);else if(uSeason==4.0)c=mix(c,vec3(0.85,0.95,1.0)*brightness*vLight,0.68);}else if(tile==1.0&&uSeason==4.0)c=mix(c,vec3(0.92,0.97,1.0)*brightness,0.88);}float liquid=step(9.5,tile)*step(tile,10.5)+step(17.5,tile)*step(tile,18.5);float shimmer=sin(vWorld.x*2.3+vWorld.z*1.7+uLiquidTime*2.1)*sin(vWorld.y*2.7-uLiquidTime*1.4);c*=1.0+liquid*step(0.001,uLiquidTime)*0.075*shimmer;float fogStart=27.0;float fogEnd=55.0;float haze=step(0.001,uLiquidTime)*(0.75+0.25*sin(uLiquidTime*0.11+vWorld.x*0.035+vWorld.z*0.045));float f=smoothstep(fogStart,fogEnd,vDistance);f=clamp(f+haze*0.045*smoothstep(18.0,48.0,vDistance),0.0,1.0);float alpha=1.0;if(uGlassPass>0.5){if(vLight<0.0){"+WATER_SHADER+"}else{float ax=min(abs(vLight-0.82),abs(vLight-0.66));float ay=min(abs(vLight-1.0),abs(vLight-0.49));float az=min(abs(vLight-0.88),abs(vLight-0.73));vec3 n=vec3(0.0,0.0,1.0);if(ax<ay&&ax<az)n=vec3(1.0,0.0,0.0);else if(ay<az)n=vec3(0.0,1.0,0.0);vec3 eye=uGlassEye-vWorld;vec3 viewDir=eye/max(length(eye),0.001);float rim=1.0-clamp(abs(dot(n,viewDir)),0.0,1.0);rim=rim*rim*rim;vec3 reflected=reflect(-viewDir,n);vec3 environment=mix(vec3(0.20,0.25,0.24),uFog*1.1+vec3(0.05),smoothstep(-0.4,0.6,reflected.y))*brightness;float shine=pow(max(dot(reflect(-normalize(vec3(-0.4,0.85,0.25)),n),viewDir),0.0),24.0);c=mix(c,environment,0.10+rim*0.30)+vec3(shine*0.12*brightness);alpha=0.34+rim*0.20;}if(uSeason==4.0&&vLight<0.0&&vLight>-16.0&&vWorld.y>12.98&&vWorld.y<13.02&&uGlassEye.y>13.0){c=mix(c,vec3(0.68,0.87,1.0)*brightness,0.58);alpha=max(alpha,0.62);}}gl_FragColor=vec4(mix(c,uFog,f),alpha);}";
    final GameView view;
    final ArtRenderer art=new ArtRenderer();
    World world;
    int program,texture,pos,uv,light,mvp,camera,fog,ambient,glassPass,glassEye,liquidTime,seasonUniform,lamps,sampler,terrainElements;
    final float[] lampData=new float[32],lampDistances=new float[8];float lampTimer;
    final float[] projection=new float[16],look=new float[16],matrix=new float[16];
    Mesh[] meshes=new Mesh[0];int meshCols,meshRows;
    long last;boolean measuring;
    final RenderMetrics metrics=new RenderMetrics();
    int width,height;
    final ViewFrustum frustum=new ViewFrustum();
    final int[] viewport=new int[4];
    final float[] playerScreen=new float[4];
    static final int[][] EDGES={{0,1},{1,3},{3,2},{2,0},{4,5},{5,7},{7,6},{6,4},{0,4},{1,5},{2,6},{3,7}};
    static final int[][] N={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    static final float[][] F={
        {1,0,0,1,1,0,1,1,1,1,0,1}, {0,0,1,0,1,1,0,1,0,0,0,0},
        {0,1,0,0,1,1,1,1,1,1,1,0}, {0,0,1,0,0,0,1,0,0,1,0,1},
        {1,0,1,1,1,1,0,1,1,0,0,1}, {0,0,0,0,1,0,1,1,0,1,0,0}
    };
    static final float[] SHADE={.82f,.66f,1,.49f,.88f,.73f};
    static final int[] ORDER={0,1,2,0,2,3};
    static final class Mesh{int buffer,count,glassBuffer,glassCount;boolean dirty=true;}
    VoxelRenderer(GameView view){this.view=view;}
    static int shader(int type,String source){int s=GLES20.glCreateShader(type);GLES20.glShaderSource(s,source);GLES20.glCompileShader(s);int[] ok=new int[1];GLES20.glGetShaderiv(s,GLES20.GL_COMPILE_STATUS,ok,0);if(ok[0]==0)throw new IllegalStateException(GLES20.glGetShaderInfoLog(s));return s;}
    @Override public void onSurfaceCreated(GL10 unused,EGLConfig config){
        art.init();
        String vs="uniform mat4 uM;uniform vec3 uCamera;attribute vec3 aPos;attribute vec2 aUv;attribute float aLight;varying vec2 vUv;varying float vLight;varying float vDistance;varying vec3 vWorld;void main(){vWorld=aPos;gl_Position=uM*vec4(aPos,1.0);vUv=aUv;vLight=aLight;vDistance=distance(aPos,uCamera);}";
        String fs=FRAGMENT_SHADER;
        program=GLES20.glCreateProgram();GLES20.glAttachShader(program,shader(GLES20.GL_VERTEX_SHADER,vs));GLES20.glAttachShader(program,shader(GLES20.GL_FRAGMENT_SHADER,fs));GLES20.glLinkProgram(program);int[] linked=new int[1];GLES20.glGetProgramiv(program,GLES20.GL_LINK_STATUS,linked,0);if(linked[0]==0)throw new IllegalStateException(GLES20.glGetProgramInfoLog(program));
        pos=GLES20.glGetAttribLocation(program,"aPos");uv=GLES20.glGetAttribLocation(program,"aUv");light=GLES20.glGetAttribLocation(program,"aLight");mvp=GLES20.glGetUniformLocation(program,"uM");camera=GLES20.glGetUniformLocation(program,"uCamera");fog=GLES20.glGetUniformLocation(program,"uFog");ambient=GLES20.glGetUniformLocation(program,"uAmbient");glassPass=GLES20.glGetUniformLocation(program,"uGlassPass");glassEye=GLES20.glGetUniformLocation(program,"uGlassEye");seasonUniform=GLES20.glGetUniformLocation(program,"uSeason");liquidTime=GLES20.glGetUniformLocation(program,"uLiquidTime");lamps=GLES20.glGetUniformLocation(program,"uLamps[0]");sampler=GLES20.glGetUniformLocation(program,"uTex");
        ensureMeshes(view.world,true);int[] ids=new int[1];
        GLES20.glGenBuffers(1,ids,0);terrainElements=ids[0];
        short[] indices=TerrainIndices.pattern();ShortBuffer elements=ByteBuffer.allocateDirect(indices.length*2).order(ByteOrder.nativeOrder()).asShortBuffer();elements.put(indices).flip();
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER,terrainElements);GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER,indices.length*2,elements,GLES20.GL_STATIC_DRAW);GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER,0);
        GLES20.glGenTextures(1,ids,0);texture=ids[0];GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,texture);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_NEAREST);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_NEAREST);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);
        try(java.io.InputStream stream=view.getContext().getAssets().open("blocks.png")){BitmapFactory.Options opts=new BitmapFactory.Options();opts.inMutable=true;Bitmap bitmap=BitmapFactory.decodeStream(stream,null,opts);moonTiles(bitmap);GLUtils.texImage2D(GLES20.GL_TEXTURE_2D,0,bitmap,0);bitmap.recycle();}catch(Exception e){throw new IllegalStateException(e);}
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);GLES20.glEnable(GLES20.GL_CULL_FACE);GLES20.glCullFace(GLES20.GL_BACK);GLES20.glFrontFace(GLES20.GL_CCW);
        last=System.nanoTime();
    }
    @Override public void onSurfaceChanged(GL10 gl,int w,int h){width=w;height=h;viewport[2]=w;viewport[3]=h;GLES20.glViewport(0,0,w,h);Matrix.perspectiveM(projection,0,72,(float)w/h,.08f,70);}
    void ensureMeshes(World target,boolean newContext){
        int cols=(target==null?World.W:target.width)/16,rows=(target==null?World.D:target.depth)/16;
        if(!newContext&&cols==meshCols&&rows==meshRows)return;
        if(!newContext&&meshes.length>0){int[] old=new int[meshes.length*2];for(int i=0;i<meshes.length;i++){old[i*2]=meshes[i].buffer;old[i*2+1]=meshes[i].glassBuffer;}GLES20.glDeleteBuffers(old.length,old,0);}
        meshCols=cols;meshRows=rows;meshes=new Mesh[cols*rows];int[] ids=new int[meshes.length*2];GLES20.glGenBuffers(ids.length,ids,0);for(int i=0;i<meshes.length;i++){meshes[i]=new Mesh();meshes[i].buffer=ids[i*2];meshes[i].glassBuffer=ids[i*2+1];}
    }
    void dirty(int x,int z){for(int zz=Math.max(0,(z-1)/16);zz<=Math.min(meshRows-1,(z+1)/16);zz++)for(int xx=Math.max(0,(x-1)/16);xx<=Math.min(meshCols-1,(x+1)/16);xx++)meshes[zz*meshCols+xx].dirty=true;}
    static final class Floats{float[] values=new float[8192];int size;void add(float a,float b,float c,float u,float v,float l){if(size+6>values.length)values=java.util.Arrays.copyOf(values,values.length*2);values[size++]=a;values[size++]=b;values[size++]=c;values[size++]=u;values[size++]=v;values[size++]=l;}}
    final VoxelMesher terrainMesher=new VoxelMesher();
    FloatBuffer terrainBuffer=ByteBuffer.allocateDirect(8192*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    void mesh(int cx,int cz,Mesh mesh){
        long started=System.nanoTime();
        terrainMesher.build(world,cx,cz,false);
        if(terrainBuffer.capacity()<terrainMesher.size)terrainBuffer=ByteBuffer.allocateDirect(terrainMesher.values.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        terrainBuffer.clear();terrainBuffer.put(terrainMesher.values,0,terrainMesher.size).flip();
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,mesh.buffer);GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER,terrainMesher.size*4,terrainBuffer,GLES20.GL_STATIC_DRAW);mesh.count=terrainMesher.size/6;
        terrainMesher.build(world,cx,cz,true);
        if(terrainBuffer.capacity()<terrainMesher.size)terrainBuffer=ByteBuffer.allocateDirect(terrainMesher.values.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        terrainBuffer.clear();terrainBuffer.put(terrainMesher.values,0,terrainMesher.size).flip();
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,mesh.glassBuffer);GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER,terrainMesher.size*4,terrainBuffer,GLES20.GL_STATIC_DRAW);mesh.glassCount=terrainMesher.size/6;mesh.dirty=false;
        metrics.mesh(System.nanoTime()-started);
    }
    // Owned by the GL thread. The lobby stays modal until the new scene is drawn.
    Runnable afterFirstFrame;
    boolean lightEffects;
    @Override public void onDrawFrame(GL10 gl){
        long now=System.nanoTime(),interval=now-last;float dt=Math.min(.05f,interval*1e-9f);last=now;
        boolean sample=measuring&&!view.activity.paused;measuring=!view.activity.paused;
        world=view.world;if(world==null)return;
        ensureMeshes(world,false);
        if(world!=view.renderedWorld){for(Mesh m:meshes)m.dirty=true;view.renderedWorld=world;lampTimer=0;}
        synchronized(world){
            metrics.economical=view.economy;
            lightEffects=view.economy||metrics.reduced;
            if(!view.activity.paused&&!view.activity.access.blocked)view.tick(dt);
            if(world.machines.meshDirty){for(Mesh m:meshes)m.dirty=true;world.machines.meshDirty=false;}
            long changed=world.online?0:world.nature.takeDirtyChunks();for(int i=0;i<meshes.length&&i<64;i++)if((changed&(1L<<i))!=0)meshes[i].dirty=true;
            float daylight=world.weather.light(world);float skyR=.025f+.505f*daylight*daylight,skyG=.035f+.725f*daylight*daylight,skyB=.09f+.77f*daylight*daylight;
            if(world.online){
                float shade=world.weather.onlineShade();
                float amber=4*shade*(1-shade);
                skyR+=.40f*amber;skyG+=.08f*amber;skyB-=.06f*amber;
            }
            float overcast=world.weather.cloud;
            skyR*=1-.15f*overcast;skyG*=1-.32f*overcast;skyB*=1-.33f*overcast;
            daylight*=1-.18f*overcast-.08f*world.weather.rain;
            if(world.moon){skyR=.009f;skyG=.015f;skyB=.057f;daylight=.94f;}
            Ships.Hull exterior=view.helm.exterior;
            if(exterior!=null){skyR=.009f;skyG=.016f;skyB=.064f;daylight=1;}
            GLES20.glClearColor(skyR,skyG,skyB,1);GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);
            float dx=-(float)Math.sin(world.yaw)*(float)Math.cos(world.pitch),dy=(float)Math.sin(world.pitch),dz=-(float)Math.cos(world.yaw)*(float)Math.cos(world.pitch);
            float eyeHeight=world.y-(world.home.seat<0?0:.38f);
            Tracks.Ride ride=world.tracks.ride;
            if(exterior!=null)Matrix.setLookAtM(look,0,0,0,14,0,0,0,0,1,0);
            else if(ride.oriented()){
                float[] v=ride.view;
                Matrix.setLookAtM(look,0,world.x,eyeHeight,world.z,world.x+v[0],eyeHeight+v[1],world.z+v[2],v[3],v[4],v[5]);
            }else Matrix.setLookAtM(look,0,world.x,eyeHeight,world.z,world.x+dx,eyeHeight+dy,world.z+dz,0,1,0);
            Matrix.multiplyMM(matrix,0,projection,0,look,0);frustum.update(matrix);
            GLES20.glUseProgram(program);GLES20.glUniformMatrix4fv(mvp,1,false,matrix,0);GLES20.glUniform3f(camera,world.x,world.y,world.z);GLES20.glUniform3f(glassEye,world.x,world.y,world.z);GLES20.glUniform3f(fog,skyR,skyG,skyB);GLES20.glUniform1f(ambient,daylight);GLES20.glUniform1f(glassPass,0f);GLES20.glUniform1f(seasonUniform,world.horizon.season);GLES20.glUniform1f(liquidTime,(now*1e-9f)%10000f);lampTimer-=dt;if(lampTimer<=0){findLamps();lampTimer=.5f;}GLES20.glUniform4fv(lamps,8,lampData,0);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,texture);GLES20.glUniform1i(sampler,0);
            GLES20.glEnableVertexAttribArray(pos);GLES20.glEnableVertexAttribArray(uv);GLES20.glEnableVertexAttribArray(light);
            int drawn=0,culled=0;
            if(exterior!=null){
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,0);
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER,0);
                GLES20.glUniform3f(camera,0,0,0);
                GLES20.glUniform1f(liquidTime,0);
                drawOrbit(exterior);
                view.target=null;
            }else{
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER,terrainElements);
            for(int i=0;i<meshes.length;i++){Mesh m=meshes[i];int cx=i%meshCols,cz=i/meshCols;float dxChunk=cx*16+8-world.x,dzChunk=cz*16+8-world.z;
                OnlineSession online=view.activity.online==null?null:view.activity.online.session;
                if(dxChunk*dxChunk+dzChunk*dzChunk>72*72||world.online&&(online==null||!online.canMove(cx*16+8,cz*16+8))){if(world.online&&(m.count>0||m.glassCount>0)){GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,m.buffer);GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER,0,null,GLES20.GL_STATIC_DRAW);GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,m.glassBuffer);GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER,0,null,GLES20.GL_STATIC_DRAW);m.count=0;m.glassCount=0;m.dirty=true;}continue;}
                if(m.dirty)mesh(cx,cz,m);
                // Retain the existing prewarming order, including off-camera
                // meshes, so turning never creates a new rebuild backlog.
                if(!frustum.intersects(cx*16,0,cz*16,cx*16+16,World.H,cz*16+16)){culled++;continue;}
                drawn++;
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,m.buffer);
                // Ordinary chunks use one draw. Even a fully alternating liquid
                // volume remains valid with bounded 16-bit batches on ES 2/3.
                for(int first=0;first<m.count;first+=TerrainIndices.MAX_VERTICES){
                    int count=Math.min(TerrainIndices.MAX_VERTICES,m.count-first),offset=first*24;
                    GLES20.glVertexAttribPointer(pos,3,GLES20.GL_FLOAT,false,24,offset);GLES20.glVertexAttribPointer(uv,2,GLES20.GL_FLOAT,false,24,offset+12);GLES20.glVertexAttribPointer(light,1,GLES20.GL_FLOAT,false,24,offset+20);GLES20.glDrawElements(GLES20.GL_TRIANGLES,count/4*6,GLES20.GL_UNSIGNED_SHORT,0);
                }
            }
            // Fish and hulls must occupy depth before water and glass blend over them.
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,0);
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER,0);
            drawMobs();
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER,terrainElements);
            GLES20.glEnable(GLES20.GL_BLEND);GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA);GLES20.glDepthMask(false);GLES20.glUniform1f(glassPass,1f);
            for(int i=0;i<meshes.length;i++){Mesh m=meshes[i];if(m.glassCount==0)continue;int cx=i%meshCols,cz=i/meshCols;
                float ddx=cx*16+8-world.x,ddz=cz*16+8-world.z;
                if(ddx*ddx+ddz*ddz>72*72||!frustum.intersects(cx*16,0,cz*16+16-16,cx*16+16,World.H,cz*16+16))continue;
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,m.glassBuffer);
                for(int first=0;first<m.glassCount;first+=TerrainIndices.MAX_VERTICES){int count=Math.min(TerrainIndices.MAX_VERTICES,m.glassCount-first),offset=first*24;
                    GLES20.glVertexAttribPointer(pos,3,GLES20.GL_FLOAT,false,24,offset);GLES20.glVertexAttribPointer(uv,2,GLES20.GL_FLOAT,false,24,offset+12);GLES20.glVertexAttribPointer(light,1,GLES20.GL_FLOAT,false,24,offset+20);GLES20.glDrawElements(GLES20.GL_TRIANGLES,count/4*6,GLES20.GL_UNSIGNED_SHORT,0);
                }
            }
            GLES20.glUniform1f(glassPass,0f);GLES20.glDepthMask(true);GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER,0);GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER,0);
            view.target=world.ray(6);if(world.survival.aimed(world)==null)outline(view.target);if(view.mechanics.highlightUntil>System.currentTimeMillis())for(int[] selected:view.mechanics.highlights)outline(selected);art.draw(world,matrix);
            }
            view.hud.postInvalidate();
            if(sample)metrics.frame(System.nanoTime()-now,interval,drawn,culled);
            if(afterFirstFrame!=null){
                Runnable done=afterFirstFrame;afterFirstFrame=null;
                view.activity.runOnUiThread(done);
            }
        }
    }
    void findLamps(){
        java.util.Arrays.fill(lampData,0);float[] distances=lampDistances;java.util.Arrays.fill(distances,Float.MAX_VALUE);
        for(Furniture.Item p:world.home.all.values()){
            if(p.kind!=Furniture.LAMP||!p.on||!p.clear(world))continue;
            Ships.Hull h=p.hull(world);
            float x=p.px(h),y=p.py(h)+1.82f,z=p.pz(h);
            float d=(x-world.x)*(x-world.x)+(y-world.y)*(y-world.y)+(z-world.z)*(z-world.z);
            if(d>144)continue;
            for(int i=0;i<8;i++)if(d<distances[i]){
                for(int j=7;j>i;j--){distances[j]=distances[j-1];System.arraycopy(lampData,(j-1)*4,lampData,j*4,4);}
                distances[i]=d;lampData[i*4]=x;lampData[i*4+1]=y;lampData[i*4+2]=z;lampData[i*4+3]=1;break;
            }
        }
        int cx=(int)world.x,cy=(int)world.y,cz=(int)world.z;
        for(int x=cx-8;x<=cx+8;x++)for(int z=cz-8;z<=cz+8;z++)for(int y=cy-6;y<=cy+5;y++){
            int b=world.get(x,y,z);float heat=world.forge.heat(x,y,z);if(!Materials.luminous(b)&&!Materials.burning(world,x,y,z)&&heat<=0)continue;float d=(x+.5f-world.x)*(x+.5f-world.x)+(y+.5f-world.y)*(y+.5f-world.y)+(z+.5f-world.z)*(z+.5f-world.z);
            for(int i=0;i<8;i++)if(d<distances[i]){for(int j=7;j>i;j--){distances[j]=distances[j-1];System.arraycopy(lampData,(j-1)*4,lampData,j*4,4);}distances[i]=d;lampData[i*4]=x+.5f;lampData[i*4+1]=y+.5f;lampData[i*4+2]=z+.5f;lampData[i*4+3]=b==16?.4f:heat>0?.25f+.7f*heat:1;break;}
        }
    }
    final Floats creatures=new Floats();
    FloatBuffer creatureBuffer=ByteBuffer.allocateDirect(100000*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    void cube(float x,float y,float z,float sx,float sy,float sz,int tile){
        for(int face=0;face<6;face++)for(int corner:ORDER){float[] f=F[face];float u=(tile*32+((corner==0||corner==1)?.5f:31.5f))/2048f,v=(corner==0||corner==3)?31.5f/32:.5f/32;
            creatures.add(x+f[corner*3]*sx,y+f[corner*3+1]*sy,z+f[corner*3+2]*sz,u,v,tile==24||tile==35||tile==36?1.2f:SHADE[face]);}
    }
    static final class PlayerLabel {final String name;final int color;final float x,y;PlayerLabel(String name,float x,float y,int color){this.color=color;this.name=name;this.x=x;this.y=y;}}
    volatile java.util.List<PlayerLabel> playerLabels=java.util.Collections.emptyList();
    final java.util.Map<String,OnlinePose> avatarPositions=new java.util.HashMap<>();
    void shipBlock(Ships.Hull h,float x,int y,float z,int tile,int mask){
        for(int face=0;face<6;face++)if((mask&(1<<face))!=0){
            float[] f=F[face];
            for(int corner:ORDER){
                int k=corner*3;float a=f[k]-.5f,c=f[k+2]-.5f;
                creatures.add(x+a*h.cos+c*h.sin,y+f[k+1]+h.offset(x+a*h.cos+c*h.sin,z-a*h.sin+c*h.cos),z-a*h.sin+c*h.cos,
                    (tile*32+(corner<2?.5f:31.5f))/2048f,(corner==0||corner==3?31.5f:.5f)/32,SHADE[face]);
            }
        }
    }
    void actorPart(float cx,float feet,float cz,float yaw,float ox,float oy,float oz,float sx,float sy,float sz,int tile){
        float sin=(float)Math.sin(yaw),cos=(float)Math.cos(yaw);
        for(int face=0;face<6;face++)for(int corner:ORDER){float[] f=F[face];float xx=ox+f[corner*3]*sx,zz=oz+f[corner*3+2]*sz;boolean plainSkin=Math.abs(tile)==25&&(tile<0||face!=5);int atlas=Math.abs(tile);
            if(tile>255){
                pigment(cx+xx*cos+zz*sin,feet+oy+f[corner*3+1]*sy,cz-xx*sin+zz*cos,tile,.4f+.6f*SHADE[face]);
                continue;
            }
            float u=(atlas*32+(plainSkin?2.5f:(corner==0||corner==1)?.5f:31.5f))/2048f,v=plainSkin?2.5f/32:(corner==0||corner==3)?31.5f/32:.5f/32;
            creatures.add(cx+xx*cos+zz*sin,feet+oy+f[corner*3+1]*sy,cz-xx*sin+zz*cos,u,v,SHADE[face]);
        }
    }
    final java.util.Set<String> seenAvatars=new java.util.HashSet<>();
    void drawPlayers(){
        OnlineSession online=view.activity.online==null?null:view.activity.online.session;
        if(!world.online||online==null){playerLabels=java.util.Collections.emptyList();avatarPositions.clear();return;}
        Ships.Hull steering=world.ships.all.get(view.helm.driving);
        long serverNow=view.art.now();
        world.ships.trail.sample(steering,serverNow);
        java.util.List<OnlineSession.Player> players=online.players;
        if(players.isEmpty()||players.size()==1&&players.get(0).uid.equals(online.firebase.uid)){playerLabels=java.util.Collections.emptyList();avatarPositions.clear();return;}
        java.util.List<PlayerLabel> labels=new java.util.ArrayList<>();java.util.Set<String> seen=seenAvatars;seen.clear();
        for(OnlineSession.Player player:players){
            if(player.uid.equals(online.firebase.uid)||!online.readyRegions.contains(player.sector))continue;
            float targetX=player.sector%online.side*World.W+player.x,targetZ=player.sector/online.side*World.D+player.z;
            if((targetX-world.x)*(targetX-world.x)+(targetZ-world.z)*(targetZ-world.z)>65*65)continue;seen.add(player.uid);
            OnlinePose pose=avatarPositions.get(player.uid);if(pose==null){pose=new OnlinePose();avatarPositions.put(player.uid,pose);}
            pose.receive(player.receivedAt,targetX,player.y,targetZ,player.yaw);float[] p=pose.at(System.nanoTime());
            float remaining=(targetX-p[0])*(targetX-p[0])+(targetZ-p[2])*(targetZ-p[2]);
            if(!player.sailing&&!world.tracks.railway.lines.isEmpty()&&world.tracks.railway.project(player.serverTime,serverNow,targetX,player.y,targetZ,p))remaining=0;
            if(!player.sailing&&steering!=null&&pose.rider.project(world.ships.trail,steering,player.serverTime,serverNow,targetX,player.y,targetZ,p))remaining=0;
            if(!player.sailing&&steering==null)for(Ships.Hull h:world.ships.all.values())
                if(h.pilotMatches(player.uid)&&h.liveTime>0&&serverNow<h.until){
                    p[0]=h.cx()+h.cos*h.seatX()+h.sin*h.seatZ();
                    p[2]=h.cz()-h.sin*h.seatX()+h.cos*h.seatZ();
                    if(h.road||h.air)p[1]=Ships.y(h.helm)+2.61f+h.offset(p[0],p[2]);
                    remaining=0;break;
                }
            boolean suit=false;
            if(!player.sailing)for(Ships.Hull rocket:world.ships.all.values()){
                if(!rocket.flight||rocket.rocket==null)continue;
                float relative=player.y-rocket.rocket.height(rocket.until-player.serverTime);
                if(!rocket.deck(targetX,relative+rocket.lift,targetZ)&&!rocket.deck(targetX,player.y,targetZ))continue;
                p[0]=targetX;p[2]=targetZ;
                p[1]=Math.round((rocket.deck(targetX,player.y,targetZ)?player.y-rocket.lift:relative)-1.6f)+1.61f+rocket.lift;
                suit=true;remaining=0;break;
            }
            float x=p[0],feet=p[1]-1.6f,z=p[2],yaw=p[3],swing=remaining>.0004f?(float)Math.sin(System.nanoTime()*1e-9*7)*.09f:0;int shirt=27+OnlineWorld.colorIndex(player.uid);
            if(player.sailing){ship(x,p[1]-Boat.EYE,z,yaw,0,player.engine);swing=0;}
            if(suit){
                actorPart(x,feet,z,yaw,-.31f,.62f,-.21f,.62f,.6f,.42f,0xeaf7ff);
                actorPart(x,feet,z,yaw,-.32f,1.19f,-.32f,.64f,.62f,.64f,0xf3f8ff);
                actorPart(x,feet,z,yaw,-.27f,1.33f,-.35f,.54f,.31f,.08f,0xe9a448);
                actorPart(x,feet,z,yaw,-.23f,.58f,.21f,.46f,.64f,.2f,0x59748b);
            }else{
            actorPart(x,feet,z,yaw,-.25f,.65f,-.15f,.5f,.55f,.3f,shirt);actorPart(x,feet,z,yaw,-.22f,1.2f,-.22f,.44f,.44f,.44f,25);
            }
            actorPart(x,feet,z,yaw,-.24f,0,-.14f+swing,.19f,.65f,.28f,26);actorPart(x,feet,z,yaw,.05f,0,-.14f-swing,.19f,.65f,.28f,26);
            actorPart(x,feet,z,yaw,-.4f,.6f,-.13f-swing,.15f,.6f,.26f,-25);actorPart(x,feet,z,yaw,.25f,.6f,-.13f+swing,.15f,.6f,.26f,-25);
            float[] screen=playerScreen;if(view.hints()&&GLU.gluProject(x,feet+1.85f,z,look,0,projection,0,viewport,0,screen,0)==1&&screen[2]>0&&screen[2]<1&&world.clearLine(world.x,world.y,world.z,x,feet+1.6f,z))labels.add(new PlayerLabel(player.name,screen[0],height-screen[1],player.color));
        }
        avatarPositions.keySet().retainAll(seen);playerLabels=java.util.Collections.unmodifiableList(labels);
    }
    /** Visual-only mining debris; never persisted or synchronized over the network. */
    static final class MiningBurst {
        final float x,y,z;final int tile;final long started;
        MiningBurst(int x,int y,int z,int tile,long started){this.x=x+.5f;this.y=y+.5f;this.z=z+.5f;this.tile=tile;this.started=started;}
    }
    int particleCount;
    void particle(float x,float y,float z,float sx,float sy,float sz,int tile){if(particleCount++<150)cube(x,y,z,sx,sy,sz,tile);}
    final java.util.ArrayDeque<MiningBurst> miningBursts=new java.util.ArrayDeque<>();
    void miningDebris(int x,int y,int z,int block){
        if(block<=0||miningBursts.size()>=12)return;
        miningBursts.addLast(new MiningBurst(x,y,z,Materials.tile(block),System.nanoTime()));
    }
    void drawMiningDebris(){
        long now=System.nanoTime();
        while(!miningBursts.isEmpty()&&(now-miningBursts.peekFirst().started)*1e-9f>.7f)miningBursts.removeFirst();
        for(MiningBurst burst:miningBursts){
            float age=(now-burst.started)*1e-9f;
            if(age<0||age>.7f||Math.abs(burst.x-world.x)>16||Math.abs(burst.z-world.z)>16)continue;
            for(int i=0;i<8;i++){
                float a=i*2.3999632f+burst.x*1.37f+burst.z*.73f;
                float speed=.5f+(i%3)*.2f;
                float x=burst.x+(float)Math.cos(a)*speed*age;
                float z=burst.z+(float)Math.sin(a)*speed*age;
                float y=burst.y+.5f*age-2.8f*age*age+(i%4)*.08f;
                particle(x,y,z,.07f,.07f,.07f,burst.tile);
            }
        }
    }
    /** Local-only lava embers and smoke. No world mutation or Firebase writes. */
    void drawLavaAtmosphere(){
        int px=(int)Math.floor(world.x),pz=(int)Math.floor(world.z),emitted=0;
        float time=(System.nanoTime()*1e-9f)%10000f;
        for(int x=Math.max(1,px-9);x<Math.min(world.width-1,px+10)&&emitted<32;x++)
            for(int z=Math.max(1,pz-9);z<Math.min(world.depth-1,pz+10)&&emitted<32;z++){
                long hash=(world.seed^(x*73856093L)^(z*19349663L))*0x9E3779B97F4A7C15L;
                if((hash&(lightEffects?7:3))!=0)continue;
                if(!frustum.intersects(x-1,world.y-10,z-1,x+2,world.y+11,z+2))continue;
                int y=-1;
                for(int yy=Math.min(World.H-2,(int)world.y+7);yy>=Math.max(1,(int)world.y-9);yy--)
                    if(world.get(x,yy,z)==15&&world.get(x,yy+1,z)==0){y=yy;break;}
                if(y<0)continue;
                float phase=(time*.6f+((hash>>>8)&255)/255f)%1f;
                float bx=x+.5f+(float)Math.sin(time*1.3f+x)*.2f;
                float bz=z+.5f+(float)Math.cos(time*1.1f+z)*.2f;
                // Rising ember and a larger, dimmer smoke puff above the lava.
                particle(bx,y+1.02f+phase*.75f,bz,.065f,.065f,.065f,24);
                if(phase>.22f){
                    float drift=(phase-.22f)*.27f;
                    particle(bx+drift,y+1.25f+phase*1.1f,bz-drift,.12f+phase*.09f,.10f+phase*.06f,.12f+phase*.09f,3);
                }
                emitted++;
            }
    }
    final int[] effects=new int[32];
    int effectCount;
    World effectWorld;
    long nextEffects;
    void drawMaterialEffects(){
        long now=System.nanoTime();
        if(effectWorld!=world||now>=nextEffects){
            effectWorld=world;nextEffects=now+(lightEffects?200000000L:100000000L);
            effectCount=0;
            int px=(int)world.x,py=(int)world.y,pz=(int)world.z;
            for(int y=Math.max(1,py-9);y<Math.min(World.H,py+7)&&effectCount<32;y++)
                for(int z=Math.max(0,pz-9);z<Math.min(world.depth,pz+10)&&effectCount<32;z++)
                    for(int x=Math.max(0,px-9);x<Math.min(world.width,px+10)&&effectCount<32;x++){
                        int b=world.get(x,y,z);
                        if(b==Materials.CRYSTAL||b==Materials.EMBER||b==Materials.COAL&&Materials.burning(world,x,y,z))
                            effects[effectCount++]=world.idx(x,y,z);
                    }
        }
        float t=(now%1000000000000L)*1e-9f;
        for(int i=0;i<effectCount;i++){
            int index=effects[i],x=index%world.width,z=index/world.width%world.depth,y=index/world.width/world.depth;
            if(world.machines.hidden.get(index)||!frustum.intersects(x,y,z,x+1,y+3,z+1))continue;
            int b=world.get(x,y,z);
            boolean burning=Materials.burning(world,x,y,z);
            if(b!=Materials.CRYSTAL&&b!=Materials.EMBER&&!burning)continue;
            float phase=(t*.7f+x*.31f+z*.17f)%1f;
            if(burning){
                particle(x+.3f,y+1+phase*.65f,z+.35f,.16f,.30f*(1-phase)+.10f,.13f,24);
                particle(x+.6f,y+1.2f+phase*1.1f,z+.6f,.18f,.15f,.18f,3);
            }else particle(x+.15f+phase*.6f,y+1.05f+(float)Math.sin(t+x)*.13f,z+.5f,.045f,.045f,.045f,b==Materials.CRYSTAL?35:36);
        }
    }
    volatile java.util.List<ResourceClues.Clue> resourceClues=java.util.Collections.emptyList();volatile String resourceHint="";
    World clueWorld;int clueRevision=-1,clueX=-1000,clueZ=-1000;long nextClues;
    void drawResourceClues(){
        long now=System.nanoTime();if(world!=clueWorld){resourceClues=java.util.Collections.emptyList();resourceHint="";nextClues=0;}int x=(int)world.x/4,z=(int)world.z/4;
        if(now>=nextClues){nextClues=now+1000000000L;OnlineSession session=view.activity.online==null?null:view.activity.online.session;
            if(world!=clueWorld||world.revision!=clueRevision||x!=clueX||z!=clueZ){
                resourceClues=ResourceClues.collect(world,world.x,world.z,new ResourceClues.Visible(){public boolean ready(int x,int z){return !world.online||session!=null&&session.canMove(x,z);}public boolean edited(int x,int y,int z){if(!world.online)return world.materials.touched.get(world.idx(x,y,z));if(session==null)return true;int region=OnlineWorld.sectorAt(x,z,session.side);OnlineSession.Region r=session.regions.get(region);return r==null||r.versions.containsKey(x-region%session.side*World.W+"_"+y+"_"+(z-region/session.side*World.D));}});
                clueWorld=world;clueRevision=world.revision;clueX=x;clueZ=z;
            }
        }
        resourceHint="";float nearest=36;float time=(now*1e-9f)%10000f;
        for(ResourceClues.Clue c:resourceClues){if(Math.abs(c.y+1-world.y)>8)continue;float distance=c.distance(world.x,world.z);if(distance<nearest){nearest=distance;resourceHint=c.text();}
            float bx=c.x+.35f,by=c.y+1.02f,bz=c.z+.35f;int tile=c.type==17?33:c.type==20?35:34;
            particle(bx,by,bz,.14f,c.type==20?.22f:.08f,.13f,tile);particle(bx+.24f,by,bz+.14f,.09f,.07f,.10f,tile);
            float phase=(time*.55f+c.x*.17f+c.z*.31f)%1f;if(c.type==15){particle(bx+.10f,by+.18f+phase*.8f,bz+.1f,.10f+phase*.08f,.10f,.10f+phase*.08f,3);if(phase<.3f)particle(bx+.16f,by+.12f,bz+.14f,.04f,.04f,.04f,24);}else if(c.type==20)particle(bx+.13f,by+.34f+(float)Math.sin(time*2+c.x)*.08f,bz+.08f,.045f,.045f,.045f,35);
        }
    }
    // Orthonormal basis along a segment, with the same atlas and depth test as blocks.
    void beam(float ax,float ay,float az,float bx,float by,float bz,float width,int tile){
        float x=bx-ax,y=by-ay,z=bz-az,len=(float)Math.sqrt(x*x+y*y+z*z);
        if(len<.0001f)return;
        float h=(float)Math.hypot(x,z),ux=h<.0001f?width:z/h*width,uz=h<.0001f?0:-x/h*width;
        float vx=y*uz/len,vy=(z*ux-x*uz)/len,vz=-y*ux/len;
        for(int face=0;face<6;face++)for(int corner:ORDER){
            float[] f=F[face];int k=corner*3;float t=f[k],u=f[k+1]-.5f,v=f[k+2]-.5f;
            creatures.add(ax+x*t+ux*u+vx*v,ay+y*t+vy*v,az+z*t+uz*u+vz*v,
                (tile*32+(corner<2?.5f:31.5f))/2048f,(corner==0||corner==3?31.5f:.5f)/32,
                tile==11?1.2f:SHADE[face]);
        }
    }
    void wheel(Machines.Rig r){
        Gondolas g=r.cabins;
        float cx=r.px[0],cy=r.py[0],cz=r.pz[0];
        if(Math.abs(cx-world.x)>55||Math.abs(cz-world.z)>55)return;
        float radius=g.radius+4;
        if(!frustum.intersects(cx-radius,cy-radius,cz-radius,cx+radius,cy+radius,cz+radius))return;
        int detail=lightEffects?3:6,segments=g.count*detail;
        float lastX=0,lastY=0,lastZ=0;
        for(int i=0;i<=segments;i++){
            double t=r.pose+i*Machines.TAU/(double)segments;
            float offset=g.radius*(float)Math.sin(t);
            float x=cx+(g.alongX?0:offset),y=cy-g.radius*(float)Math.cos(t),z=cz-(g.alongX?offset:0);
            if(i>0)beam(lastX,lastY,lastZ,x,y,z,.14f,17);
            if(i%detail==0&&i<segments){
                beam(cx,cy,cz,x,y,z,.09f,17);
                beam(x,y,z,g.x[i/detail],y,g.z[i/detail],.14f,11);
            }
            lastX=x;lastY=y;lastZ=z;
        }
        for(int i=0;i<g.count;i++){
            float x=g.x[i],y=g.y[i],z=g.z[i],h=Gondolas.HALF;
            if(!frustum.intersects(x-2,y-1,z-2,x+2,y+3,z+2))continue;
            int color=27+i%5;
            cube(x-h,y-.16f,z-h,h*2,.16f,h*2,9);
            cube(x-h,y+Gondolas.HEIGHT,z-h,h*2,.16f,h*2,color);
            cube(x-.07f,y+2.2f,z-.07f,.14f,.34f,.14f,17);
            for(int j=-1;j<=1;j+=2){
                for(int k=-1;k<=1;k+=2)cube(x+j*.85f-.05f,y,z+k*.85f-.05f,.1f,2.1f,.1f,17);
                if(g.alongX)cube(x-h,y,z+j*.86f-.06f,2*h,.78f,.12f,color);
                else cube(x+j*.86f-.06f,y,z-h,.12f,.78f,2*h,color);
            }
            if(g.alongX)cube(x-.86f*g.side-.06f,y,z-h,.12f,.78f,2*h,color);
            else cube(x-h,y,z-.86f*g.side-.06f,2*h,.78f,.12f,color);
        }
    }
    void cart(float x,float y,float z,float yaw){
        actorPart(x,y,z,yaw,-.45f,.13f,-.53f,.9f,.15f,1.06f,34);
        actorPart(x,y,z,yaw,-.45f,.28f,.38f,.9f,.87f,.13f,7);
        for(int side=-1;side<=1;side+=2){
            actorPart(x,y,z,yaw,side*.4f-.05f,.28f,-.52f,.1f,.53f,.96f,7);
            actorPart(x,y,z,yaw,side*.4f-.04f,.81f,-.51f,.08f,.06f,.94f,11);
            for(int end=-1;end<=1;end+=2)
                actorPart(x,y,z,yaw,side*.27f-.07f,.02f,end*.32f-.12f,.14f,.22f,.24f,33);
            actorPart(x,y,z,yaw,side*.4f-.04f,.7f,-.61f,.08f,.91f,.1f,17);
        }
        actorPart(x,y,z,yaw,-.45f,1.57f,-.65f,.9f,.08f,.12f,11);
    }
    void ship(float x,float y,float z,float yaw,float speed,int power){
        float bob=.03f*(float)Math.sin(System.nanoTime()*3e-9);
        y+=bob;
        actorPart(x,y,z,yaw,-.52f,-.2f,-1.13f,1.04f,.31f,2.26f,9);
        for(int side=-1;side<=1;side+=2){
            actorPart(x,y,z,yaw,side*.54f-.07f,-.12f,-1.09f,.14f,.67f,2.18f,5);
            actorPart(x,y,z,yaw,side*.54f-.08f,.55f,-1.09f,.16f,.09f,2.18f,9);
            actorPart(x,y,z,yaw,-.42f,-.12f,side*1.16f-.16f,.84f,.78f,.32f,9);
            actorPart(x,y,z,yaw,side*.34f-.06f,.66f,-1.22f,.12f,.29f,.12f,17);
            actorPart(x,y,z,yaw,side*.34f-.08f,.95f,-1.24f,.16f,.17f,.16f,11);
        }
        actorPart(x,y,z,yaw,-.5f,.28f,.25f,1,.12f,.32f,9);
        actorPart(x,y,z,yaw,-.48f,.78f,-.86f,.96f,.12f,.12f,5);
        for(int side=-1;side<=1;side+=2)
            actorPart(x,y,z,yaw,side*.42f-.05f,.1f,-.86f,.1f,.68f,.12f,5);
        if(power>0){
            actorPart(x,y,z,yaw,-.37f,.64f,.85f,.74f,.51f,.46f,34);
            for(int i=0;i<power;i++){
                float offset=(i-1.5f)*.18f;
                actorPart(x,y,z,yaw,offset-.07f,1.15f,.95f,.14f,.22f,.2f,18);
                actorPart(x,y,z,yaw,offset-.07f,.91f,-.89f,.14f,.07f,.16f,18);
            }
            for(int side=-1;side<=1;side+=2)
                actorPart(x,y,z,yaw,side*.54f-.05f,.64f,-1,.1f,.04f,2,36);
        }
        if(Math.abs(speed)>1)for(int i=0;i<8;i++){
            float u=(float)((System.nanoTime()*1e-9*2+i*.13)%1);
            actorPart(x,y,z,yaw,(i%2==0?1:-1)*(.57f+u*.36f),.05f,(speed>0?1:-1)*(.6f+u*1.7f),.12f,.05f,.2f,12);
        }
    }
    // Direct RGB for the small wildlife models. Keep them in the existing creature batch.
    static final int[] SPECTRUM={0xff595e,0xff963a,0xffdf46,0x68db72,0x44c6ff,0x6570ed,0xcf74ff};
    void pigment(float x,float y,float z,int rgb,float shade){
        creatures.add(x,y,z,shade*((rgb>>16)&255)/255f,shade*((rgb>>8)&255)/255f,2+shade*(rgb&255)/255f);
    }
    void rainbow(){
        Wildlife.Animal a=world.wildlife.bow;
        if(a==null||Math.hypot(a.x-world.x,a.z-world.z)>78)return;
        int n=lightEffects?16:32;
        float cx=a.x+12.5f,y=a.y+1,z=a.z+.5f;
        for(int i=0;i<n;i++){
            double t=Math.PI*i/n,u=Math.PI*(i+1)/n;
            float ax=(float)Math.cos(t),ay=(float)Math.sin(t),bx=(float)Math.cos(u),by=(float)Math.sin(u);
            for(int j=0;j<SPECTRUM.length;j++){
                float r=13.4f-.4f*j;
                for(int face=0;face<2;face++)for(int k:ORDER){
                    int v=face==0?k:3-k;
                    float radius=v<2?r:r-.4f;
                    boolean first=v==0||v==3;
                    pigment(cx+radius*(first?ax:bx),y+radius*(first?ay:by),z,SPECTRUM[j],1);
                }
            }
        }
    }
    static final int EYE=0x182338,WHITE=0xfffbef,GOLD=0xffc635;
    void animalPart(float growth,float x,float y,float z,float yaw,float dx,float dy,float dz,float width,float height,float depth,int tile){
        actorPart(x,y,z,yaw,dx*growth,dy*growth,dz*growth,width*growth,height*growth,depth*growth,tile);
    }
    void visitor(Wildlife.Animal a,float growth,float x,float y,float z,float r){
        int kind=a.kind;
        float t=a.stride;
        if(kind==Habitats.CHAMELEON){
            int coat=a.joy>0?0xffae38:a.graze>.3f?0x43cba8:a.graze<-.3f?0xa9d83c:0x50af49;
            animalPart(growth,x,y,z,r,-.12f,.22f,-.11f,.24f,.37f,.21f,coat);
            animalPart(growth,x,y,z,r,-.158f,.54f,-.11f,.316f,.20f,.24f,coat);
            animalPart(growth,x,y,z,r,-.09f,.39f,.09f,.18f,.06f,.025f,0xf6d84a);
            for(int side=-1;side<=1;side+=2){
                animalPart(growth,x,y,z,r,side*.13f-.06f,.62f,.04f,.12f,.12f,.12f,GOLD);
                animalPart(growth,x,y,z,r,side*.13f-.025f,.65f,.16f,.05f,.06f,.02f,EYE);
                for(int end=-1;end<=1;end+=2)
                    animalPart(growth,x,y,z,r,side*.16f-.06f,.37f+end*(.113f+side*a.stride*.045f),-.16f,.12f,.067f,.18f,coat);
            }
            animalPart(growth,x,y,z,r,-.03f,.05f,0,.06f,.21f,.065f,coat);
            animalPart(growth,x,y,z,r,-.03f,.035f,.04f,.06f,.06f,.15f,coat);
            animalPart(growth,x,y,z,r,-.03f,.06f,.16f,.06f,.09f+.04f*a.joy,.055f,coat);
            return;
        }
        if(kind==Habitats.FIREFLY){
            float s=.055f+.025f*t+.03f*a.joy;
            animalPart(growth,x,y,z,r,-s,0,-s,2*s,2*s,2*s,0xf6ff67);
            if(!lightEffects)for(int side=-1;side<=1;side+=2)
                animalPart(growth,x,y,z,r,side*.09f-.045f,s+.035f*t,0,.09f,.018f,.05f,0xb7f3f6);
            return;
        }
        if(kind==Habitats.FISH||kind==Habitats.BIRD){
            boolean bird=kind==Habitats.BIRD;
            int coat=bird?0x387ed1:0xff8540;
            animalPart(growth,x,y,z,r,-.13f,0,-.28f,.26f,.26f,.53f,coat);
            animalPart(growth,x,y,z,r,-.095f,.015f,-.3f,.19f,.095f,.35f,WHITE);
            animalPart(growth,x,y,z,r,-.08f+(bird?0:t*.1f),.05f,.24f,.16f,bird?.07f:.22f,.19f,bird?0x254493:GOLD);
            if(bird)animalPart(growth,x,y,z,r,-.06f,.1f,-.41f,.12f,.09f,.14f,GOLD);
            for(int side=-1;side<=1;side+=2){
                animalPart(growth,x,y,z,r,side*.12f-.03f,.15f,-.26f,.06f,.06f,.06f,EYE);
                if(bird)animalPart(growth,x,y,z,r,side<0?-.44f:.11f,.13f+.09f*t,-.11f,.33f,.065f,.29f,0x79cfff);
                else animalPart(growth,x,y,z,r,side*.15f-.04f,.05f,.02f,.08f,.13f,.12f,GOLD);
            }
            return;
        }
        if(kind==Habitats.TURTLE||kind==Habitats.FROG||kind==Habitats.RAIN_FROG){
            boolean shell=kind==Habitats.TURTLE;
            int coat=shell?0x83a846:kind==Habitats.FROG?0x8ed646:0x26c4f5;
            animalPart(growth,x,y,z,r,-.23f,.06f,-.2f,.46f,.2f,.52f,shell?0x487040:coat);
            animalPart(growth,x,y,z,r,-.15f,.12f,-.39f,.30f,.17f,.23f,coat);
            if(shell)animalPart(growth,x,y,z,r,-.17f,.26f,-.13f,.34f,.09f,.37f,0x779144);
            for(int side=-1;side<=1;side+=2){
                animalPart(growth,x,y,z,r,side*.105f-.036f,.24f,-.40f,.072f,.08f,.08f,EYE);
                for(int end=-1;end<=1;end+=2)
                    animalPart(growth,x,y,z,r,side*.21f-.06f,0,end*.18f-.04f+.04f*t*side,.12f,.1f,.14f,coat);
            }
            return;
        }
        boolean fox=kind==Habitats.FOX,camel=kind==Habitats.CAMEL;
        int coat=camel?0xd7a35f:WHITE;
        float s=fox?.52f:1,neck=fox?.12f:camel?.72f:.54f;
        animalPart(growth,x,y,z,r,-.29f*s,.57f*s,-.6f*s,.58f*s,.57f*s,1.26f*s,coat);
        animalPart(growth,x,y,z,r,-.19f*s,.9f*s,-.64f*s,.38f*s,neck,.38f*s,coat);
        float head=1+neck-.08f*a.joy;
        animalPart(growth,x,y,z,r,-.24f*s,head*s,-.96f*s,.48f*s,.41f*s,.62f*s,coat);
        animalPart(growth,x,y,z,r,-.18f*s,head*s,-1.12f*s,.36f*s,.20f*s,.23f*s,fox?EYE:camel?0x98603f:0xffb3cd);
        for(int side=-1;side<=1;side+=2){
            animalPart(growth,x,y,z,r,(side*.19f-.04f)*s,(head+.20f)*s,-.98f*s,.08f*s,.09f*s,.06f*s,EYE);
            animalPart(growth,x,y,z,r,(side*.17f-.055f)*s,(head+.4f)*s,-.59f*s,.11f*s,.19f*s,.15f*s,fox?0xa9bfd2:coat);
            for(int end=-1;end<=1;end+=2){
                float foot=(end*.45f+side*end*t*.1f-.08f)*s;
                animalPart(growth,x,y,z,r,(side*.2f-.08f)*s,0,foot,.16f*s,.6f*s,.16f*s,coat);
                animalPart(growth,x,y,z,r,(side*.2f-.09f)*s,0,foot-.01f,.18f*s,.13f*s,.18f*s,0x574154);
            }
        }
        if(camel)animalPart(growth,x,y,z,r,-.23f,1.13f,-.1f,.46f,.3f,.49f,coat);
        if(fox||camel)animalPart(growth,x,y,z,r,-.1f*s,.77f*s,.58f*s,.2f*s,.22f*s,.65f*s,coat);
        else{
            for(int i=0;i<3;i++)animalPart(growth,x,y,z,r,-.09f+.02f*i,head+.4f+i*.13f,-.85f,.18f-.04f*i,.14f,.15f,GOLD);
            for(int i=0;i<7;i++){
                animalPart(growth,x,y,z,r,-.14f,head+.29f-i*.145f,-.35f,.28f,.15f,.22f,SPECTRUM[i]);
                animalPart(growth,x,y,z,r,-.09f+.04f*t,1.05f-i*.12f,.63f+i*.05f,.18f,.15f,.17f,SPECTRUM[i]);
                if(a.joy>0)animalPart(growth,x,y,z,r,(i-3)*.35f,1.7f+a.joy+(i%2)*.24f,-.3f,.09f,.09f,.09f,SPECTRUM[i]);
            }
        }
    }
    // The two unused atlas slots follow the existing material tiles.
    static void moonTiles(Bitmap atlas){
        for(int x=0;x<32;x++)for(int y=0;y<32;y++){
            int grain=Moon.hash(182,x,y)%19;
            int shade=155+grain;
            for(int i=1;i<=5;i++){
                int dx=x-Moon.hash(34,i,0)%32,dy=y-Moon.hash(66,i,1)%32;
                int r=dx*dx+dy*dy;
                if(r<3+i*2)shade+=dy>0?16:-28;
            }
            atlas.setPixel(39*32+x,y,android.graphics.Color.rgb(shade-6,shade,shade+12));
            int gem=0xff4b5067+grain*0x010101;
            if(Math.abs(x-11)*2+Math.abs(y-14)<13||Math.abs(x-23)*2+Math.abs(y-22)<9)
                gem=x<11||x>21?0xffab8cfe:0xffe6d9ff;
            atlas.setPixel(40*32+x,y,gem);
        }
    }
    // A fixed star field and a stepped blue Earth, relative to the viewer.
    void lunarSky(){
        for(int i=1;i<=128;i++){
            int h=Moon.hash(400,i,0);
            float a=world.x+(h%101-50),b=world.y+10+(h/101%42),c=world.z+(h/4242%101-50);
            if(!frustum.intersects(a,b,c,a+.2f,b+.2f,c+.2f))continue;
            float size=i%7==0?.17f:.09f;
            actorPart(a,b,c,0,0,0,0,size,size,size,i%5==0?0xffdda1:0xc2dcff);
        }
        float x=world.x+8,y=world.y+15,z=world.z-36;
        if(!frustum.intersects(x-5,y-5,z-5,x+5,y+5,z+5))return;
        for(int row=-5;row<=5;row++)for(int col=-5;col<=5;col++){
            int r=row*row+col*col;
            if(r>30)continue;
            int color=Math.abs(row)==5||row==2&&col<1||row==-3&&col>=1?0xe2f7ff:
                (col+2)*(col+2)+(row-1)*(row-1)<6||col>1&&row<1&&r<15?0x4abc89:r>23?0x72cbea:0x287ad5;
            actorPart(x,y,z,0,col*.72f,row*.72f,.22f*(float)Math.sqrt(31-r),.73f,.73f,.48f,color);
        }
    }
    void drawWeather(){
        if(world.moon){lunarSky();return;}
        if(world.online){
            float time=world.weather.solarTime;
            boolean moon=time>=465&&time<705;
            float fraction=moon?(time-465)/240:((time+15)%720)/480;
            double angle=fraction*Math.PI;
            float x=world.x+34*(float)Math.cos(angle),y=world.y+30*(float)Math.sin(angle),z=world.z-10;
            if(frustum.intersects(x-2,y-2,z-2,x+2,y+2,z+2))
                actorPart(x,y,z,0,-1.6f,-1.6f,-1.6f,3.2f,3.2f,3.2f,moon?0xd4eaff:0xffe26b);
        }
        rainbow();
        Weather weather=world.weather;
        if(weather.cloud>0)for(int i=0;i<16;i++){
            float x=(float)Math.floorMod(i*37,80)+80*weather.drift;
            x+=80*Math.round((world.x-x)/80);
            float z=i*29%80;z+=80*Math.round((world.z-z)/80);
            float y=World.H+3+i%4+(1-weather.cloud)*30;
            if(!frustum.intersects(x-7,y,z-4,x+7,y+3,z+4))continue;
            actorPart(x,y,z,0,-6,0,-3,12,weather.cloud*1.3f,6,12);
            actorPart(x,y,z,0,-3,0,-2,6,weather.cloud*2.7f,5,12);
        }
        if(weather.rain<=0)return;
        int eye=(int)world.y;
        for(Ships.Hull h:world.ships.all.values())
            for(int j=eye;j<World.H;j++)if(h.at(world.x,j-Math.round(h.offset(world.x,world.z)),world.z))return;
        // Bound both the number of drops and the cost of checking for roofs.
        for(int i=0;i<(lightEffects?24:72)*weather.rain;i++){
            float x=(i*67%109)*.11f,z=(i*43%113)*.106f;
            x+=12*Math.round((world.x-x)/12);z+=12*Math.round((world.z-z)/12);
            float y=eye+5-((weather.fall+i*.618f)%1)*7;
            if(!frustum.intersects(x,y,z,x+.02f,y+.24f,z+.02f))continue;
            if(!weather.exposed(world,(int)Math.floor(x),(int)y,(int)Math.floor(z)))continue;
            if(world.horizon.season==4)actorPart(x,y,z,0,0,0,0,.075f,.075f,.075f,0xf5fbff);
            else actorPart(x,y,z,0,0,0,0,.018f,.23f,.018f,12);
        }
    }
    volatile java.util.List<PlayerLabel> petLabels=java.util.Collections.emptyList();
    void drawWildlife(){
        java.util.List<PlayerLabel> names=null;
        for(Wildlife.Animal a:world.wildlife.nearby){
            float x=a.px,y=a.py,z=a.pz,r=a.yaw;
            if((x-world.x)*(x-world.x)+(z-world.z)*(z-world.z)>22*22||Math.abs(y-world.y)>18)continue;
            if(!frustum.intersects(x-1,y-.2f,z-1,x+1,y+2,z+1))continue;
            boolean duck=a.kind==Wildlife.DUCK,hare=a.kind==Wildlife.HARE;
            float scale=hare?.63f:duck?.72f:a.kind>=Wildlife.DOG?.8f:1;
            float growth=a.pet!=null&&a.pet.born>0?a.pet.size(System.currentTimeMillis()):1;
            scale*=growth;
            if(a.pet==null&&a.kind<=Wildlife.CAT&&(x-world.x)*(x-world.x)+(z-world.z)*(z-world.z)>(lightEffects?12*12:18*18)){
                actorPart(x,y,z,r,-.32f*scale,.14f*scale,-.38f*scale,.64f*scale,.4f*scale,.76f*scale,a.kind==Wildlife.DUCK?0xfff1de:0xb88654);
                actorPart(x,y,z,r,-.21f*scale,.44f*scale,-.59f*scale,.42f*scale,.44f*scale,.42f*scale,a.kind==Wildlife.DUCK?0x357855:0xe9bc89);
                continue;
            }
            if(a.joy>0){
                float s=.105f*a.joy,base=y+1.05f*scale+.32f*a.joy;
                for(int side=-1;side<=1;side+=2)
                    actorPart(x,base,z,world.yaw,side*s*.85f-s*.72f,s,-s*.4f,1.44f*s,1.15f*s,s,7);
                actorPart(x,base,z,world.yaw,-s,0,-s*.4f,2*s,1.15f*s,s,7);
                actorPart(x,base,z,world.yaw,-s*.42f,-s*.68f,-s*.4f,.84f*s,s,s,7);
            }
            if(a.pet!=null){
                if(a.pet.mode!=Pets.ZOO){
                    actorPart(x,y,z,r,-.34f*scale,.44f*scale,-.49f*scale,.68f*scale,.14f*scale,.14f*scale,7);
                    actorPart(x,y,z,r,-.065f*scale,.32f*scale,-.54f*scale,.13f*scale,.14f*scale,.07f*scale,11);
                }
                float[] screen=playerScreen;
                if(view.showPlayerHints&&Math.abs(x-world.x)<13&&Math.abs(z-world.z)<13&&
                    GLU.gluProject(x,y+1.4f*scale,z,look,0,projection,0,viewport,0,screen,0)==1&&screen[2]>0&&screen[2]<1&&
                    world.clearLine(world.x,world.y,world.z,x,y+.55f,z,true)){
                    if(names==null)names=new java.util.ArrayList<>();
                    names.add(new PlayerLabel(a.pet.name,screen[0],height-screen[1],a.pet.owner==world.pets.local?0xffffdb76:0xffffffff));
                }
            }
            if(a.kind>=Habitats.FISH){visitor(a,growth,x,y,z,r);continue;}
            if(a.kind==Wildlife.DOG||a.kind==Wildlife.CAT){
                companion(a,growth,x,y,z,r,a.kind==Wildlife.CAT);continue;
            }
            int coat=hare?2:12;
            float head=y+(duck?.28f*scale:0)-a.graze*.36f*scale;
            actorPart(x,y,z,r,-.32f*scale,.24f*scale,-.45f*scale,.64f*scale,.56f*scale,.9f*scale,coat);
            actorPart(x,head,z,r,-.22f*scale,.45f*scale,-.72f*scale,.44f*scale,.45f*scale,.4f*scale,duck?1:hare?2:5);
            actorPart(x,head,z,r,-.15f*scale,.47f*scale,-.84f*scale,.30f*scale,.12f*scale,.15f*scale,duck?11:hare?12:25);
            actorPart(x,y,z,r,-.12f*scale,.42f*scale,.41f*scale,.24f*scale,.24f*scale,.2f*scale,12);
            for(int side=-1;side<=1;side+=2){
                actorPart(x,head,z,r,(side*.14f-.045f)*scale,.7f*scale,-.74f*scale,.09f*scale,.09f*scale,.04f*scale,33);
                if(duck){
                    actorPart(x,y,z,r,(side*.23f-.035f)*scale,.25f*scale,-.21f*scale,.07f*scale,.2f*scale,.47f*scale,9);
                    continue;
                }
                actorPart(x,head,z,r,(side*(hare?.13f:.24f)-.055f)*scale,(hare?.86f:.76f)*scale,-.54f*scale,
                    .11f*scale,(hare?.51f:.13f)*scale,.13f*scale,coat);
                for(int end=-1;end<=1;end+=2){
                    float swing=hare?0:side*end*a.stride*.1f;
                    actorPart(x,y,z,r,(side*.2f-.07f)*scale,0,(end*.31f-.08f+swing)*scale,.14f*scale,.29f*scale,.16f*scale,5);
                }
            }
        }
        petLabels=names==null?java.util.Collections.emptyList():names;
    }
    void companion(Wildlife.Animal a,float growth,float x,float y,float z,float r,boolean cat){
        int coat=cat?3:9;
        float head=y+.04f*a.joy*growth;
        animalPart(growth,x,y,z,r,-.235f,.23f,-.41f,.47f,.4f,.82f,coat);
        animalPart(growth,x,head,z,r,-.24f,.43f,-.73f,.48f,.44f,.42f,coat);
        animalPart(growth,x,head,z,r,-.16f,.45f,cat?-.80f:-.91f,.32f,.18f,cat?.10f:.2f,12);
        animalPart(growth,x,head,z,r,-.065f,.55f,cat?-.82f:-.93f,.13f,.095f,.04f,33);
        for(int side=-1;side<=1;side+=2){
            animalPart(growth,x,head,z,r,side*.13f-.04f,.68f,-.75f,.08f,.095f,.03f,33);
            animalPart(growth,x,head,z,r,side*(cat?.16f:.265f)-.055f,cat?.83f:.56f,-.58f,.11f,cat?.18f:.29f,.19f,cat?3:5);
            for(int end=-1;end<=1;end+=2){
                float stride=side*end*a.stride*.11f;
                animalPart(growth,x,y,z,r,side*.15f-.065f,0,end*.28f-.07f+stride,.13f,.29f,.14f,coat);
            }
        }
        float wag=(float)Math.sin(world.wildlife.checked*.001+a.stride+12*a.joy)*(.025f+.16f*a.joy);
        for(int i=0;i<4;i++)animalPart(growth,x,y,z,r,-.055f+wag*i*.33f,.49f+i*(cat?.12f:.065f),.37f+i*(cat?.04f:.09f),.11f,.15f,.14f,i==3?12:coat);
    }
    final Tracks.Frame railA=new Tracks.Frame(),railB=new Tracks.Frame();
    void shapedRail(Tracks.Node n,boolean ghost,boolean far){
        int steps=n.kind==Tracks.BANK?8:n.kind==Tracks.DROP?24:8*n.radius();
        if(far)steps/=2;
        Tracks.Frame a=railA,b=railB;
        a.at(n,0,1);
        int color=ghost?(view.rail.allowed?1:7):17;
        for(int i=1;i<=steps;i++){
            b.at(n,(float)i/steps,1);
            if(far)beam(a.x,a.y,a.z,b.x,b.y,b.z,.19f,color);
            else{
                for(int side=-1;side<=1;side+=2){
                    float r=side*.27f;
                    beam(a.x+r*a.rx,a.y+r*a.ry,a.z+r*a.rz,b.x+r*b.rx,b.y+r*b.ry,b.z+r*b.rz,.09f,color);
                }
                if(i%2==0)beam(a.x-.42f*a.rx,a.y-.42f*a.ry,a.z-.42f*a.rz,
                    a.x+.42f*a.rx,a.y+.42f*a.ry,a.z+.42f*a.rz,.105f,ghost?color:5);
            }
            Tracks.Frame swap=a;a=b;b=swap;
        }
        if(n.special()){
            float x=n.outX()+n.fx()+.5f,y=n.outY()+1.14f,z=n.outZ()+n.fz()+.5f;
            if(ghost||n.b==null)beam(a.x,a.y,a.z,x,y,z,.22f,11);
        }
    }
    void coasterCar(Tracks.Frame p){
        // Crossbars and side guards use the same local axes as the rider.
        for(int end=-1;end<=1;end+=2){
            float x=p.x+end*.43f*p.fx+.24f*p.ux,y=p.y+end*.43f*p.fy+.24f*p.uy,z=p.z+end*.43f*p.fz+.24f*p.uz;
            beam(x-.43f*p.rx,y-.43f*p.ry,z-.43f*p.rz,x+.43f*p.rx,y+.43f*p.ry,z+.43f*p.rz,.18f,34);
            for(int side=-1;side<=1;side+=2){
                float a=x+side*.4f*p.rx,b=y+side*.4f*p.ry,c=z+side*.4f*p.rz;
                beam(a,b,c,a+.67f*p.ux,b+.67f*p.uy,c+.67f*p.uz,.1f,7);
            }
        }
        for(int side=-1;side<=1;side+=2){
            float x=p.x+side*.4f*p.rx+.91f*p.ux,y=p.y+side*.4f*p.ry+.91f*p.uy,z=p.z+side*.4f*p.rz+.91f*p.uz;
            beam(x-.47f*p.fx,y-.47f*p.fy,z-.47f*p.fz,x+.47f*p.fx,y+.47f*p.fy,z+.47f*p.fz,.11f,11);
        }
    }
    void drawTracks(){
        Tracks tracks=world.tracks;
        tracks.link(world);
        for(Tracks.Node n:tracks.nodes.values()){
            float x=n.x-world.x,y=n.y-world.y,z=n.z-world.z,d=x*x+y*y+z*z;
            if(n.special()){
                if(d<2401)shapedRail(n,false,d>900);
                continue;
            }
            if(d>1024||!frustum.intersects(n.x-2,n.y-2,n.z-2,n.x+3,n.y+3,n.z+3))continue;
            if(n.kind==Tracks.BANK){shapedRail(n,false,false);continue;}
            int accent=Tracks.TILES[n.kind];
            if(d>(lightEffects?196:400)){
                beam(n.x(0),n.y(0),n.z(0),n.x(1),n.y(1),n.z(1),.18f,accent);
                continue;
            }
            int parts=n.ax==-n.bx&&n.az==-n.bz?1:4;
            for(int i=0;i<parts;i++){
                float a=(float)i/parts,b=(float)(i+1)/parts;
                float r=.27f/(float)Math.hypot(n.dx(a),n.dz(a)),s=.27f/(float)Math.hypot(n.dx(b),n.dz(b));
                for(int side=-1;side<=1;side+=2)
                    beam(n.x(a)+side*r*n.dz(a),n.y(a),n.z(a)-side*r*n.dx(a),
                         n.x(b)+side*s*n.dz(b),n.y(b),n.z(b)-side*s*n.dx(b),.085f,17);
                if(n.kind!=Tracks.RAIL)
                    beam(n.x(a),n.y(a),n.z(a),n.x(b),n.y(b),n.z(b),.135f,accent);
            }
            for(float t=.25f;t<1;t+=.5f){
                float scale=.43f/(float)Math.hypot(n.dx(t),n.dz(t)),u=n.dz(t)*scale,v=-n.dx(t)*scale;
                beam(n.x(t)-u,n.y(t)-.075f,n.z(t)-v,n.x(t)+u,n.y(t)-.075f,n.z(t)+v,.12f,5);
            }
            if(n.kind==Tracks.STATION&&tracks.railway.stations.containsKey(n)){
                actorPart(x+world.x,y+world.y,z+world.z,0,-.43f,.01f,-.43f,.86f,.04f,.86f,0xf7ba43);
            }else if(n.kind==Tracks.STATION&&tracks.ride.node!=n)cart(n.x(.5f),n.y(.5f),n.z(.5f),n.yaw(.5f,-1));
        }
        long now=view.art.now();
        for(Railway.Line line:tracks.railway.lines.values()){
            line.sample(now);
            Railway.Train train=line.base.train;
            for(int i=0;i<line.cars.length;i++){
                Railway.Car car=line.cars[i];
                float x=car.x,y=car.y,z=car.z,r=car.yaw;
                if(Math.abs(x-world.x)>32||Math.abs(z-world.z)>32||!frustum.intersects(x-1,y-.2f,z-1,x+1,y+2,z+1))continue;
                actorPart(x,y,z,r,-.46f,.15f,-.78f,.92f,.19f,1.56f,0x353942);
                actorPart(x,y,z,r,-.1f,.15f,-.88f,.2f,.11f,1.76f,0x55585a);
                for(int j=0;j<4;j++)actorPart(x,y,z,r,j%2==0?-.47f:.32f,-.02f,j<2?-.66f:.34f,.15f,.33f,.32f,0x161b23);
                if(i==0){
                    actorPart(x,y,z,r,-.39f,.34f,-.74f,.78f,.55f,.81f,0xc73632);
                    actorPart(x,y,z,r,-.15f,.89f,-.54f,.30f,.42f,.30f,0x252535);
                    actorPart(x,y,z,r,-.22f,1.29f,-.61f,.44f,.14f,.44f,0x363841);
                    actorPart(x,y,z,r,-.43f,.34f,.07f,.86f,.75f,.63f,0xe9aa31);
                    actorPart(x,y,z,r,-.18f,.48f,-.77f,.36f,.25f,.03f,11);
                }else if(i<=train.coaches){
                    actorPart(x,y,z,r,-.4f,.35f,-.65f,.8f,.25f,1.3f,0x904933);
                    for(int j=0;j<2;j++){
                        actorPart(x,y,z,r,j==0?-.45f:.37f,.34f,-.73f,.08f,.56f,1.46f,0x2587a1);
                        actorPart(x,y,z,r,-.42f,.58f,j==0?-.72f:.64f,.84f,.46f,.08f,0x33b6c8);
                    }
                }else{
                    actorPart(x,y,z,r,-.44f,.34f,-.7f,.88f,.45f,1.4f,0xa66035);
                    int load=Math.min(100,train.amount-(i-train.coaches-1)*100);
                    if(load>0)actorPart(x,y,z,r,-.37f,.79f,-.58f,.74f,.1f+.006f*load,1.16f,Materials.tile(train.block));
                }
            }
        }
        if(tracks.ride.oriented())coasterCar(tracks.ride.frame);
        else if(tracks.ride.active()&&tracks.ride.train<0)cart(world.x,world.y-Tracks.EYE,world.z,tracks.ride.heading);
    }
    void drawMachines(){
        for(Machines.Rig r:world.machines.rigs.values()){
            if(!r.active)continue;
            if(r.cabins!=null)wheel(r);
            for(int i=0;i<r.parts.length;i++){
                float x=r.px[i],y=r.py[i],z=r.pz[i];
                if(Math.abs(x-world.x)>55||Math.abs(z-world.z)>55)continue;
                if(!frustum.intersects(x-1,y-1,z-1,x+1,y+1,z+1))continue;
                int type=r.parts[i].type;
                for(int face=0;face<6;face++){
                    int tile=type==1?(face==2?1:face==3?2:13):type==5&&face>=2&&face<=3?14:Materials.tile(type);
                    for(int corner:ORDER){
                        float[] f=F[face];int k=corner*3;
                        float dx=f[k]-.5f,dy=f[k+1]-.5f,dz=f[k+2]-.5f;
                        creatures.add(x+r.rx(dx,dy,dz),y+r.ry(dx,dy,dz),z+r.rz(dx,dy,dz),
                            (tile*32+(corner<2?.5f:31.5f))/2048f,(corner==0||corner==3?31.5f:.5f)/32,
                            Materials.luminous(type)?1.2f:SHADE[face]);
                    }
                }
            }
            for(Mechanics.Block b:r.buttons){
                if(Math.abs(b.x-world.x)>35||Math.abs(b.z-world.z)>35)continue;
                int light=r.moving(world.machines.now)?35:11;
                cube(b.x-.01f,b.y+.72f,b.z-.01f,1.02f,.09f,1.02f,light);
            }
        }
    }
    // Keep the entire scene in camera space. Only the transient render vertices
    // are transformed, never the deck, passenger coordinates or saved hull.
    void drawOrbit(Ships.Hull h){
        creatures.size=0;
        long left=view.helm.remaining;
        float seconds=(Rocket.SPACE-left)*.001f;
        boolean travel=Float.isFinite(h.bow);
        float t=Rocket.journey(left,travel);
        h.prepareSurface(world);
        float minX=Float.MAX_VALUE,minZ=minX,maxX=-minX,maxZ=-minX;
        int bottom=h.bottom(),top=bottom;
        for(int p:h.surface){
            int y=Ships.y(p);
            float x=h.px(p),z=h.pz(p);
            top=Math.max(top,y);
            minX=Math.min(minX,x);maxX=Math.max(maxX,x);
            minZ=Math.min(minZ,z);maxZ=Math.max(maxZ,z);
        }
        float cx=(minX+maxX)/2,cy=(top+bottom+1)*.5f+h.lift,cz=(minZ+maxZ)/2;
        float span=Math.max(top-bottom+1,(float)Math.hypot(maxX-minX+1,maxZ-minZ+1));
        float scale=(9.5f-1.6f*t)/span;
        for(int i=0;i<h.surface.length;i++){
            int p=h.surface[i],y=Ships.y(p);
            shipBlock(h,h.px(p),y,h.pz(p),Materials.tile(world.get(Ships.x(p),y,Ships.z(p))),h.faces[i]);
        }
        float ex=h.px(h.rocket.engine),ez=h.pz(h.rocket.engine),ey=bottom+1+h.lift;
        for(int j=0;j<7;j++){
            float r=.46f-.048f*j;
            float length=.44f+.06f*(float)Math.sin(seconds*29+j);
            actorPart(ex,ey,ez,0,-r,-(j+1)*length,-r,r*2,length+.12f,r*2,
                    j<2?0xfff6b8:j<5?0xffad31:0xff5029);
        }
        float yaw=view.helm.orbitYaw+seconds*.44f,pitch=view.helm.orbitPitch;
        float a=(float)Math.cos(yaw),b=(float)Math.sin(yaw),c=(float)Math.cos(pitch),s=(float)Math.sin(pitch);
        float[] v=creatures.values;
        for(int i=0;i<creatures.size;i+=6){
            float x=(v[i]-cx)*scale,y=(v[i+1]-cy)*scale,z=(v[i+2]-cz)*scale;
            float depth=z*a-x*b;
            v[i]=x*a+z*b;
            v[i+1]=y*c-depth*s+.65f;
            v[i+2]=depth*c+y*s;
        }
        float half=17.4f*width/height;
        for(int i=0;i<174;i++){
            float x=half*1.6f*((i*83%181)/90f-1);
            float y=27-(i*37.31f+seconds*(3+i%7))%54;
            float r=.035f+.018f*(i%4);
            skyPixel(x,y,-22,r,r*(1+3*(1-t)),i%3==0?0x8dbbff:0xfff9dd,1);
        }
        planet(-half*.59f,-11+6*t,15-11*t,world.moon);
        planet(half*.56f,8-3*t,travel?2+11*t:2+t,!world.moon);
        flushActors(creatures.size/6);
    }
    void skyPixel(float x,float y,float z,float rx,float ry,int color,float shade){
        for(int k:ORDER)pigment(x+(k==0||k==3?-rx:rx),y+(k<2?-ry:ry),z,color,shade);
    }
    void planet(float x,float y,float radius,boolean moon){
        float unit=radius/16;
        for(int j=-16;j<=16;j++)for(int i=-16;i<=16;i++){
            int rr=i*i+j*j;
            if(rr>256)continue;
            float depth=(float)Math.sqrt(256-rr)/16;
            int color;
            if(moon){
                int u=i+6,v=j-4,m=i-5,n=j+6;
                color=u*u+v*v<18||m*m+n*n<10||(i-8)*(i-8)+v*v<5?0x828496:0xd9d8de;
            }else{
                double coast=Math.sin(i*.37+j*.16)+Math.cos(j*.53)+Math.sin(i*.6-j*.37);
                color=Math.abs(j)>=14||Math.sin(i*.21+j*1.67)+Math.cos(i*.41-j*.7)>1.65?
                        0xe9f7ff:coast>.45?0x52ce91:rr>220?0x59deff:0x287cef;
            }
            skyPixel(x+i*unit,y+j*unit,-10,.501f*unit,.501f*unit,color,
                    .28f+.72f*Math.max(0,depth*.8f+(j-i)*.024f));
        }
    }
    void lunarCracks(){
        for(Moon.Site site:world.moonSites()){
            if(site==null||Math.abs(site.x-world.x)>7||Math.abs(site.z-world.z)>7)continue;
            int y=site.floor;
            if(world.get(site.x,y,site.z)!=Materials.POLISHED||world.get(site.x,y+1,site.z)!=0
                ||world.get(site.a(2,0),y+1,site.c(2,0))!=0||world.get(site.a(3,0),y+2,site.c(3,0))!=0)continue;
            // Small broken line flush with the stone. No distance marker or glow.
            for(int j=0;j<6;j++){
                float along=(j-2.5f)*.13f,side=(j==2||j==3?.08f:j==5?-.08f:0);
                float x=site.x+.5f+along*site.dx-side*site.dz,z=site.z+.5f+along*site.dz+side*site.dx;
                actorPart(x,y+1.003f,z,0,-.05f,0,-.05f,.1f,.009f,.1f,0x444557);
            }
        }
    }
    void drawMobs(){
        creatures.size=0;particleCount=0;
        if(world.story)for(Survival.Mob m:world.survival.mobs){float feet=m.y-1.6f,swing=(float)Math.sin(world.survival.time*5+m.x)*.1f;
            cube(m.x-.3f,feet+.5f,m.z-.22f,.6f,.65f,.44f,19);
            cube(m.x-.34f,feet+1.15f,m.z-.34f,.68f,.55f,.68f,20);
            cube(m.x-.25f,feet,m.z-.18f+swing,.2f,.5f,.36f,19);cube(m.x+.05f,feet,m.z-.18f-swing,.2f,.5f,.36f,19);
            cube(m.x-.48f,feet+.52f,m.z-.15f,.18f,.58f,.3f,19);cube(m.x+.3f,feet+.52f,m.z-.15f,.18f,.58f,.3f,19);
        }
        int sparks=0;
        for(java.util.Map.Entry<Integer,Float> hot:world.forge.glow.entrySet()){
            int i=hot.getKey(),block=world.blocks[i]&255;if(block!=13&&block!=14)continue;
            float x=i%World.W+.5f,y=i/(World.W*World.D)+1,z=i/World.W%World.D+.5f;
            if(Math.abs(x-world.x)>12||Math.abs(z-world.z)>12||Math.abs(y-world.y)>8||sparks++>=48)continue;
            float phase=(world.forge.animation*.8f+(i%17)/17f)%1f;
            particle(x+(float)Math.sin(i+phase*5)*.24f,y+phase*.7f,z+(float)Math.cos(i+phase*4)*.24f,.055f,.055f,.055f,24);
        }
        drawVegetation();drawGarden();drawRooms();drawTreasures();drawVillage();drawPlay();
        drawResourceClues();
        drawLavaAtmosphere();
        if(world.moon)lunarCracks();
        drawMaterialEffects();
        drawMiningDebris();
        drawMachines();
        for(Ships.Hull h:world.ships.all.values()){
            if(Math.hypot(Ships.x(h.helm)+h.ox-world.x,Ships.z(h.helm)+h.oz-world.z)>72)continue;
            h.prepareSurface(world);
            for(int index=0;index<h.surface.length;index++){
                int p=h.surface[index];
                int a=Ships.x(p),b=Ships.y(p),c=Ships.z(p),type=world.get(a,b,c);
                if(type==0)continue;
                float px=h.px(p),pz=h.pz(p),py=b+h.offset(px,pz);
                if(p!=h.rotor&&!frustum.intersects(px-1,py-.5f,pz-1,px+1,py+1.5f,pz+1))continue;
                if(h.road&&b==h.bottom()){
                    actorPart(px,py,pz,h.yaw,-.45f,.12f,-.45f,.9f,.76f,.9f,0x1b2028);
                    actorPart(px,py,pz,h.yaw,-.34f,0,-.34f,.68f,1,.68f,0x1b2028);
                    actorPart(px,py,pz,h.yaw,-.46f,.3f,-.46f,.92f,.4f,.92f,0x989fac);
                }else shipBlock(h,px,b,pz,Materials.tile(type),h.faces[index]);
                if(h.flight&&h.rocket!=null&&p==h.rocket.engine&&h.lift>.05f){
                    float flame=Math.min(1+h.lift,1.85f+.25f*(float)Math.sin(System.nanoTime()*3e-8));
                    actorPart(px,py,pz,0,-.28f,-flame,-.28f,.56f,flame,.56f,0xff7639);
                    actorPart(px,py,pz,0,-.36f,-flame*.6f,-.36f,.72f,flame*.6f,.72f,0xffdd70);
                }
                if(h.helicopter&&p==h.rotor){
                    float ry=h.rotorY();
                    beam(px,py+.94f,pz,px,ry+.08f,pz,.19f,14);
                    boolean spinning=view.helm.driving==h.helm||h.pilot!=0&&h.until>view.art.now()||!h.landed(world);
                    float phase=h.yaw+(spinning?(System.nanoTime()%1000000000L)*.00000001256637f:0);
                    for(int blade=0;blade<4;blade++){
                        double angle=phase+blade*Math.PI/2;
                        float dx=(float)Math.cos(angle),dz=(float)Math.sin(angle);
                        float reach=Ships.Hull.ROTOR_RADIUS;
                        beam(px,ry,pz,px+dx*(reach-.36f),ry,pz+dz*(reach-.36f),.16f,Materials.tile(Materials.BASALT));
                        beam(px+dx*(reach-.36f),ry,pz+dz*(reach-.36f),px+dx*reach,ry,pz+dz*reach,.16f,11);
                    }
                }
                if(h.plane()&&p==h.propeller){
                    float heading=h.yaw+h.bow;
                    float noseX=px-.62f*(float)Math.sin(heading),noseZ=pz-.62f*(float)Math.cos(heading);
                    float phase=(System.nanoTime()%1000000000L)*.00000002513274f;
                    if(view.helm.driving!=h.helm&&h.pilot==0&&Math.abs(h.speed)<.01f)phase=0;
                    float arm=.85f*(float)Math.cos(phase),up=.85f*(float)Math.sin(phase);
                    float u=arm*(float)Math.cos(heading),v=-arm*(float)Math.sin(heading);
                    beam(noseX-u,py+.5f-up,noseZ-v,noseX+u,py+.5f+up,noseZ+v,.11f,11);
                }
                if(h.activeMotor(world,p))
                    actorPart(px,py,pz,h.yaw,-.51f,.1f,-.51f,1.02f,.1f,1.02f,11);
                if(p==h.helm){
                    actorPart(px,py,pz,h.yaw,-.515f,.66f,-.515f,1.03f,.12f,1.03f,h.anchored?0xcb3329:11);
                    actorPart(px,py,pz,h.yaw,-.28f,1,-.28f,.56f,.03f,.56f,11);
                }
            }
        }
        drawTracks();
        drawWeather();drawWildlife();
        if(world.boat.active)ship(world.x,world.y-Boat.EYE,world.z,world.yaw,world.boat.speed,world.boat.power);
        drawPlayers();
        int opaque=creatures.size/6;
        Tracks.Node preview=view.rail.preview;
        if(preview!=null&&view.rail.tool==preview.kind)shapedRail(preview,true,false);
        flushActors(opaque);
    }
    void flushActors(int opaque){
        if(creatures.size==0)return;
        if(creatures.size>creatureBuffer.capacity())creatureBuffer=ByteBuffer.allocateDirect(Math.max(creatures.size,creatureBuffer.capacity()*2)*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        creatureBuffer.clear();creatureBuffer.put(creatures.values,0,creatures.size);creatureBuffer.position(0);GLES20.glVertexAttribPointer(pos,3,GLES20.GL_FLOAT,false,24,creatureBuffer);
        creatureBuffer.position(3);GLES20.glVertexAttribPointer(uv,2,GLES20.GL_FLOAT,false,24,creatureBuffer);creatureBuffer.position(5);GLES20.glVertexAttribPointer(light,1,GLES20.GL_FLOAT,false,24,creatureBuffer);GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,opaque);
        if(creatures.size/6>opaque){
            GLES20.glEnable(GLES20.GL_BLEND);GLES20.glDepthMask(false);
            GLES20.glBlendColor(0,0,0,.52f);
            GLES20.glBlendFunc(GLES20.GL_CONSTANT_ALPHA,GLES20.GL_ONE_MINUS_CONSTANT_ALPHA);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES,opaque,creatures.size/6-opaque);
            GLES20.glDepthMask(true);GLES20.glDisable(GLES20.GL_BLEND);
        }
    }
    /** Deterministic, local-only foliage: no block IDs, save changes or network traffic. */
    void displayPrize(float x,float y,float z,float r,int k){
        int c=Adventure.COLORS[k],dark=0x342c46;
        actorPart(x,y,z,r,-.4f,0,-.4f,.8f,.14f,.8f,dark);
        actorPart(x,y,z,r,-.32f,.14f,-.32f,.64f,.06f,.64f,0xe5ae42);
        if(k==1){
            actorPart(x,y,z,r,-.29f,.2f,-.24f,.58f,.44f,.48f,c);
            actorPart(x,y,z,r,-.21f,.2f,.24f,.42f,.18f,.18f,c);
            for(int d=-1;d<=1;d+=2){
                actorPart(x,y,z,r,d*.15f-.07f,.4f,.24f,.14f,.13f,.02f,dark);
                actorPart(x,y,z,r,d*.2f-.05f,.64f,-.21f,.1f,.19f,.11f,c);
            }
        }else if(k==5){
            actorPart(x,y,z,r,-.32f,.2f,-.16f,.64f,.64f,.32f,c);
            actorPart(x,y,z,r,-.23f,.27f,.16f,.46f,.48f,.02f,dark);
            actorPart(x,y,z,r,-.13f,.36f,.18f,.36f,.3f,.02f,c);
            actorPart(x,y,z,r,-.04f,.46f,.2f,.27f,.1f,.02f,dark);
        }else if(k==3){
            actorPart(x,y,z,r,-.12f,.2f,-.31f,.24f,.27f,.62f,c);
            for(int d=-1;d<=1;d+=2){
                actorPart(x,y,z,r,d*.15f-.13f,.26f,-.26f,.26f,.23f,.44f,0x198c87);
                for(int j=-1;j<=1;j++)actorPart(x,y,z,r,d*.26f-.12f,.21f,j*.18f,.24f,.06f,.06f,c);
            }
        }else{
            for(int i=-2;i<=2;i++){
                float h=.29f-.075f*Math.abs(i);
                actorPart(x,y,z,r,-h,.2f+(i+2)*.13f,-h,h*2,.13f,h*2,c);
            }
            actorPart(x,y,z,r,-.12f,.46f,.29f,.09f,.12f,.01f,0xffffef);
        }
    }
    void drawPlay(){
        Playground a=world.play;
        if(a.ride!=null&&a.ride.finish==Playground.LIFT){
            float x=world.x,y=world.y-1.6f,z=world.z;
            boolean seat=a.ride.on;
            actorPart(x,y,z,0,-.7f,seat?.33f:-.1f,-.64f,1.4f,.12f,1.28f,Playground.COLORS[a.ride.turn]);
            for(int d=-1;d<=1;d+=2)actorPart(x,y,z,0,d*.66f-.045f,0,-.59f,.09f,2,.09f,0x354456);
            if(!seat)actorPart(x,y,z,0,-.7f,2,-.64f,1.4f,.12f,1.28f,Playground.COLORS[a.ride.turn]);
            float t=a.elapsed/a.limit;
            actorPart(x,y,z,0,-.04f,2,-.04f,.08f,1.85f-Playground.rise(a.ride,t),.08f,0x354456);
        }
        if(a.ball){
            actorPart(a.bx,a.by,a.bz,0,-.21f,-.21f,-.21f,.42f,.42f,.42f,0xfff9eb);
            for(int d=-1;d<=1;d+=2){
                actorPart(a.bx,a.by,a.bz,0,d*.21f-.01f,-.08f,-.08f,.02f,.16f,.16f,0x203042);
                actorPart(a.bx,a.by,a.bz,0,-.08f,-.08f,d*.21f-.01f,.16f,.16f,.02f,0x203042);
            }
        }
        if(a.burst>=0)for(int j=0;j<3;j++){
            float t=a.burst-j*.47f;
            if(t<0||t>1.85f)continue;
            float x=a.fx+(j-1)*3,z=a.fz;
            if(t<.5f){actorPart(x,a.fy,z,0,0,t*8,0,.1f,.4f,.1f,0xffda41);continue;}
            t-=.5f;
            for(int i=0;i<(lightEffects?16:36);i++){
                float angle=i*2.4f,dy=(i%9-4)*.22f,dist=t*3.1f*(float)Math.sqrt(1-dy*dy),s=.135f-.077f*t;
                actorPart(x,a.fy,z,0,(float)Math.cos(angle)*dist,4+t*(dy*3+1)-2*t*t,
                    (float)Math.sin(angle)*dist,s,s,s,Playground.COLORS[(i+j)%4]);
            }
        }
        for(Furniture.Item p:a.items){
            if(!Playground.line(p.finish))continue;
            Furniture.Item q=a.pairs.get(p);
            if(q==null||p.x>q.x||p.x==q.x&&p.z>=q.z||!p.clear(world)||!q.clear(world))continue;
            boolean slide=p.finish==Playground.SLIDE;
            float dx=q.x-p.x,dz=q.z-p.z,dy=q.y-p.y;
            float len=(float)Math.hypot(dx,dz),r=(float)Math.atan2(dx,dz);
            if(!frustum.intersects(Math.min(p.x,q.x)-1,Math.min(p.y,q.y),Math.min(p.z,q.z)-1,
                Math.max(p.x,q.x)+2,Math.max(p.y,q.y)+6,Math.max(p.z,q.z)+2))continue;
            int n=(int)Math.ceil(Math.max(len*.8f,Math.abs(dy)*5));
            for(int i=0;i<n;i++){
                float t=(i+.5f)/n,x=p.x+.5f+dx*t,z=p.z+.5f+dz*t,y=p.y+1+dy*Playground.grade(p,q,t),h=len/n+.02f;
                if(slide){
                    actorPart(x,y,z,r,-.55f,-.1f,-h/2,1.1f,.18f,h,i%2==0?0x27bfe8:0x47d5fc);
                    for(int d=-1;d<=1;d+=2)actorPart(x,y,z,r,d*.61f-.06f,-.1f,-h/2,.12f,.41f,h,0xeefaff);
                }else actorPart(x,y,z,r,-.04f,3.8f,-h/2,.08f,.1f+Math.abs(dy)/n,h,0x344055);
            }
        }
    }
    void playFixture(Furniture.Item p,float x,float y,float z,float r){
        int c=Playground.COLORS[p.turn],white=0xf8fafc,steel=0x304260;
        Playground a=world.play;
        switch(p.finish){
            case Playground.JUMP:
                actorPart(x,y,z,0,-.5f,0,-.5f,1,.1f,1,0x27dd91);
                actorPart(x,y,z,0,-.39f,.1f,-.39f,.78f,.02f,.78f,steel);
                actorPart(x,y,z,0,-.2f,.12f,-.04f,.4f,.01f,.08f,white);
                actorPart(x,y,z,0,-.04f,.12f,-.2f,.08f,.01f,.4f,white);break;
            case Playground.GOAL:
                for(int d=-1;d<=1;d+=2)actorPart(x,y,z,r,d*1.55f-.07f,0,-.07f,.14f,2,.14f,white);
                actorPart(x,y,z,r,-1.62f,2,-.07f,3.24f,.16f,.14f,white);break;
            case Playground.SWING:
                float angle=a.ride==p?.84f*(float)Math.sin(a.elapsed*2.35):0;
                float sz=1.85f*(float)Math.sin(angle),sy=.48f+1.85f*(1-(float)Math.cos(angle));
                for(int d=-1;d<=1;d+=2){
                    actorPart(x,y,z,r,d*.77f-.07f,0,-.07f,.14f,2.4f,.14f,0xad6931);
                    for(int i=0;i<14;i++){
                        float f=i/14f;
                        actorPart(x,y,z,r,d*.39f-.025f,sy+f*(2.33f-sy),sz*(1-f)-.055f,.05f,.14f,.11f,steel);
                    }
                }
                actorPart(x,y,z,r,-.85f,2.32f,-.08f,1.7f,.14f,.16f,steel);
                actorPart(x,y,z,r,-.46f,sy,sz-.24f,.92f,.1f,.48f,0xfab82b);break;
            default:
                actorPart(x,y,z,0,-.49f,0,-.49f,.98f,.055f,.98f,c);
                if(p.finish==Playground.LIFT){
                    actorPart(x,y,z,0,-.85f,0,-.08f,.15f,3.85f,.16f,steel);
                    actorPart(x,y,z,0,-.85f,3.78f,-.09f,1.13f,.16f,.18f,c);
                    if(a.ride!=p){
                        actorPart(x,y,z,0,-.04f,2,-.04f,.08f,1.82f,.08f,steel);
                        actorPart(x,y,z,0,-.65f,.4f,-.56f,1.3f,.14f,1.12f,c);
                        if(!p.on)actorPart(x,y,z,0,-.65f,1.98f,-.56f,1.3f,.14f,1.12f,c);
                        for(int d=-1;d<=1;d+=2)actorPart(x,y,z,0,d*.6f-.04f,.53f,-.5f,.08f,p.on?.55f:1.46f,1,c);
                    }
                }else if(p.finish==Playground.SLIDE)
                    actorPart(x,y,z,0,-.32f,.055f,-.32f,.64f,.035f,.64f,0x36cbff);
                else{
                    actorPart(x,y,z,0,.75f,0,-.05f,.09f,2.2f,.1f,steel);
                    if(p.finish==Playground.START){
                        for(int j=0;j<3;j++)actorPart(x,y,z,0,.66f,1.89f-j*.32f,-.14f,.27f,.26f,.28f,
                            (a.start!=p||a.countdown>1?0:a.countdown>0?1:2)==j?(j==0?0xff3333:j==1?0xffbc22:0x44f761):steel);
                    }else for(int i=0;i<6;i++)actorPart(x,y,z,0,.84f+i%3*.2f,1.78f+i/3*.2f,-.04f,.2f,.2f,.08f,
                        p.finish==Playground.END?(i%2==0?white:steel):a.passed.contains(p)?white:c);
                }
        }
    }
    void drawVillage(){
        if(world.village==null)return;
        for(int i=0;i<4;i++){
            Village.Person p=world.village.people[i];
            float x=p.x,y=p.y,z=p.z,r=p.yaw,s=p.walk;
            if(!p.visible||Math.abs(x-world.x)>40||Math.abs(z-world.z)>40||
                !frustum.intersects(x-.5f,y,z-.5f,x+.5f,y+2,z+.5f))continue;
            int c=Village.COLOR[i];
            actorPart(x,y,z,r,-.26f,.58f,-.16f,.52f,.62f,.32f,c);
            actorPart(x,y,z,r,-.22f,1.2f,-.22f,.44f,.44f,.44f,25);
            for(int d=-1;d<=1;d+=2){
                actorPart(x,y,z,r,d*.13f-.1f,0,-.14f-d*s,.2f,.58f,.28f,0x423e53);
                actorPart(x,y,z,r,d*.34f-.075f,.57f,-.13f+d*s,.15f,.59f,.26f,-25);
            }
            float brim=i==0?.43f:.27f;
            actorPart(x,y,z,r,-brim,1.57f,-brim,2*brim,.07f,2*brim,i==0?0xf5c947:c);
            actorPart(x,y,z,r,-.22f,1.64f,-.22f,.44f,i==2?.21f:.12f,.44f,c);
            if(i==3)actorPart(x,y,z,r,-.2f,.59f,-.18f,.4f,.43f,.36f,0x633825);
        }
    }
    void drawTreasures(){
        if(world.adventure==null)return;
        for(Adventure.Site s:world.adventure.sites){
            float x=s.x+.5f,y=s.y+1,z=s.z+.5f;
            if(!s.valid(world)||!frustum.intersects(x-1,y,z-4,x+1,y+3,z+1))continue;
            actorPart(x,y,z,0,-.38f,0,-.38f,.76f,.04f,.76f,world.adventure.active==s.kind?0x55ffbb:0xfeba38);
            if(s.door<1){
                for(int i=-1;i<=1;i++)actorPart(x,y,z,0,i*.33f-.16f,2*s.door,-2.09f,.32f,2*(1-s.door),.18f,i==0?0xb67936:0x684432);
            }
            if(world.get(s.x,s.y+1,s.z-3)==20&&world.get(s.x,s.y+2,s.z-3)==(s.kind==2?10:0))
                displayPrize(x,y+1,z-3,0,s.kind);
        }
    }
    void drawRooms(){
        for(Furniture.Item p:world.home.all.values()){
            Ships.Hull h=p.hull(world);
            float x=p.px(h),z=p.pz(h),y=p.py(h)+1,dx=x-world.x,dz=z-world.z;
            if(dx*dx+dz*dz>(lightEffects?400:900)||Math.abs(y-world.y)>18||
               !frustum.intersects(x-1,y,z-1,x+1,y+2,z+1)||!p.clear(world))continue;
            float r=p.angle(h);
            int c=Furniture.COLORS[p.finish],wood=p.finish<3?c:0x985e38,dark=0x5d3626,gold=0xf5bd40;
            switch(p.kind){
                case Furniture.BED:
                    actorPart(x,y,z,r,-.46f,0,-.49f,.92f,.27f,.98f,wood);
                    actorPart(x,y,z,r,-.46f,.27f,-.48f,.92f,.16f,.96f,0xfff0d7);
                    actorPart(x,y,z,r,-.47f,.36f,-.14f,.94f,.13f,.64f,c);
                    actorPart(x,y,z,r,-.33f,.43f,-.46f,.66f,.11f,.26f,0xfffaf3);
                    break;
                case Furniture.CHAIR:case Furniture.TABLE:
                    boolean chair=p.kind==Furniture.CHAIR;
                    float edge=chair?.33f:.49f,top=chair?.4f:.74f;
                    actorPart(x,y,z,r,-edge,top,-edge,2*edge,.11f,2*edge,c);
                    for(int i=0;i<4;i++)actorPart(x,y,z,r,(i%2==0?-edge:edge-.11f),0,(i<2?-edge:edge-.11f),.11f,top,.11f,dark);
                    if(chair)actorPart(x,y,z,r,-edge,.51f,-edge,2*edge,.47f,.09f,wood);
                    break;
                case Furniture.SOFA:
                    actorPart(x,y,z,r,-.49f,0,-.4f,.98f,.3f,.8f,dark);
                    actorPart(x,y,z,r,-.49f,.3f,-.42f,.98f,.57f,.17f,c);
                    for(int i=0;i<2;i++){
                        actorPart(x,y,z,r,i==0?-.49f:.36f,.3f,-.26f,.13f,.31f,.68f,c);
                        actorPart(x,y,z,r,i==0?-.35f:.01f,.3f,-.25f,.34f,.18f,.65f,c);
                    }
                    break;
                case Furniture.CUPBOARD:case Furniture.SHELF:
                    actorPart(x,y,z,r,-.47f,0,-.45f,.94f,1.8f,.08f,dark);
                    for(int i=0;i<2;i++)actorPart(x,y,z,r,i==0?-.47f:.39f,0,-.37f,.08f,1.8f,.59f,c);
                    for(int i=0;i<4;i++)actorPart(x,y,z,r,-.4f,i*.57f,-.37f,.8f,.09f,.59f,c);
                    if(p.kind==Furniture.CUPBOARD&&!p.on){
                        for(int i=0;i<2;i++){
                            actorPart(x,y,z,r,i==0?-.46f:.01f,.04f,.22f,.45f,1.72f,.08f,c);
                            actorPart(x,y,z,r,i==0?-.12f:.05f,.85f,.3f,.07f,.15f,.06f,gold);
                        }
                    }else if(p.kind==Furniture.SHELF)for(int i=0;i<6;i++)
                        actorPart(x,y,z,r,-.37f+.12f*i,.66f,-.16f,.11f,.32f+.06f*(i%3),.29f,Furniture.COLORS[i+2]);
                    break;
                case Furniture.DOOR:
                    if(p.on)actorPart(x,y,z,r,-.49f,0,-.49f,.1f,1.99f,.98f,c);
                    else{
                        actorPart(x,y,z,r,-.49f,0,-.055f,.98f,1.99f,.11f,c);
                        actorPart(x,y,z,r,.26f,.87f,-.11f,.12f,.12f,.22f,gold);
                        for(int i=0;i<3;i++)actorPart(x,y,z,r,-.42f,.12f+i*.65f,-.06f,.84f,.055f,.12f,dark);
                    }
                    break;
                case Furniture.WINDOW:
                    for(int i=0;i<2;i++){
                        actorPart(x,y,z,r,i==0?-.5f:.42f,0,-.07f,.08f,1,.14f,c);
                        actorPart(x,y,z,r,-.42f,i==0?0:.92f,-.07f,.84f,.08f,.14f,c);
                    }
                    if(!p.on){
                        actorPart(x,y,z,r,-.035f,.08f,-.05f,.07f,.84f,.1f,c);
                        actorPart(x,y,z,r,-.42f,.47f,-.05f,.84f,.06f,.1f,c);
                        actorPart(x,y,z,r,-.34f,.73f,-.02f,.11f,.05f,.04f,0xb4ebff);
                    }
                    break;
                case Furniture.LAMP:
                    actorPart(x,y,z,r,-.25f,0,-.25f,.5f,.09f,.5f,wood);
                    actorPart(x,y,z,r,-.055f,.09f,-.055f,.11f,.61f,.11f,dark);
                    actorPart(x,y,z,r,-.29f,.63f,-.29f,.58f,.33f,.58f,p.on?11:c);
                    actorPart(x,y,z,r,-.3f,.6f,-.3f,.6f,.06f,.6f,c);
                    actorPart(x,y,z,r,-.12f,.21f,.06f,.24f,.13f,.09f,p.on?0x9fe766:0xa83937);
                    break;
                case Furniture.RUG:
                    actorPart(x,y,z,r,-.5f,.003f,-.5f,1,.029f,1,c);
                    actorPart(x,y,z,r,-.4f,.033f,-.4f,.8f,.01f,.8f,0xffdc92);
                    actorPart(x,y,z,r,-.35f,.044f,-.35f,.7f,.01f,.7f,c);
                    break;
                case Furniture.CURTAIN:
                    actorPart(x,y,z,r,-.5f,1.9f,-.09f,1,.09f,.18f,gold);
                    for(int j=0;j<8;j++)if(!p.on||j==0||j==7)
                        actorPart(x,y,z,r,-.5f+j*.125f,.05f,-.08f+.055f*(j%2),.125f,1.85f,.11f,c);
                    break;
                case Furniture.PLAY:playFixture(p,x,y,z,r);break;
                case Furniture.TROPHY:
                    displayPrize(x,y,z,r,p.finish);
                    break;
                case Furniture.CHEST:
                    actorPart(x,y,z,r,-.44f,0,-.37f,.88f,.51f,.74f,c);
                    actorPart(x,y,z,r,-.46f,.51f,-.39f,.92f,.18f,.78f,wood);
                    for(int i=0;i<2;i++)actorPart(x,y,z,r,i==0?-.34f:.26f,0,-.4f,.08f,.7f,.8f,dark);
                    actorPart(x,y,z,r,-.08f,.41f,.39f,.16f,.17f,.07f,gold);
                    break;
                default:break;
            }
        }
    }
    void drawGarden(){
        if(world.garden.plots.isEmpty())return;
        long now=System.currentTimeMillis();
        for(Garden.Plot p:world.garden.plots.values()){
            float x=p.x+.5f,y=p.y+1,z=p.z+.5f;
            float dx=x-world.x,dz=z-world.z,d2=dx*dx+dz*dz;
            if(d2>(lightEffects?225:484)||Math.abs(y-world.y)>18||
               !frustum.intersects(x-1,y-1,z-1,x+1,y+3,z+1)||!p.valid(world))continue;
            int k=p.kind,color=Garden.COLOR[k],stage=p.stage(world,now);
            boolean near=d2<100;
            if(k>=Garden.WOOD){
                actorPart(x,y,z,0,-.502f,-1.002f,-.502f,1.004f,1.004f,1.004f,color);
                if(near)for(int j=1;j<=3;j++)actorPart(x,y,z,0,-.504f,-j*.25f,-.504f,1.008f,.025f,1.008f,0x71412c);
            }else if(p.tree()){
                float h=p.basket>0?1.8f:.34f+.48f*stage;
                float r=.18f+h*.27f;
                actorPart(x,y,z,0,-.16f,0,-.16f,.32f,h,.32f,Garden.COLOR[Garden.WOOD+k-Garden.TREE]);
                actorPart(x,y,z,0,-r,h*.8f,-r,r*2,r*1.35f,r*2,k==6?0xffa4bd:k==5?0x9abb36:0x468840);
                if(near)actorPart(x,y,z,0,-r*.62f,h*.8f+r,-r*.62f,r*1.24f,r*.9f,r*1.24f,k==6?0xffc7d7:0x7dba4d);
                if(stage==3)for(int j=0;j<4;j++)actorPart(x,y,z,j*1.5708f,-.19f,h*.85f,-r-.09f,.18f,.22f,.18f,color);
            }else if(k==Garden.HIVE){
                actorPart(x,y,z,0,-.35f,0,-.35f,.7f,.72f,.7f,color);
                actorPart(x,y,z,0,-.39f,.66f,-.39f,.78f,.1f,.78f,0x733517);
                actorPart(x,y,z,0,-.36f,.25f,-.36f,.72f,.1f,.72f,stage==3?0xffed75:0x5b3524);
                if(near&&world.garden.flowers(world,p)){
                    float t=(now%6000)*.0010472f+x;
                    for(int j=0;j<(lightEffects?1:3);j++,t+=2.1f){
                        float bx=x+.85f*(float)Math.sin(t),bz=z+.85f*(float)Math.cos(t),by=y+1+.21f*(float)Math.sin(t*3);
                        actorPart(bx,by,bz,-t,-.08f,0,-.06f,.19f,.12f,.12f,0xffc338);
                        actorPart(bx,by,bz,-t,-.03f,0,-.065f,.05f,.13f,.13f,0x342622);
                        actorPart(bx,by,bz,-t,-.04f,.12f,-.14f,.09f,.035f,.28f,0xbaefff);
                    }
                }
            }else if(k==Garden.LILY){
                actorPart(x,y,z,0,-.39f,.01f,-.38f,.76f,.043f,.76f,0x358e4b);
                actorPart(x,y,z,.6f,-.18f,.05f,-.18f,.36f,.1f,.36f,color);
                actorPart(x,y,z,0,-.07f,.15f,-.07f,.14f,.06f,.14f,0xffaf34);
            }else if(k==Garden.BUSH){
                actorPart(x,y,z,0,-.42f,0,-.42f,.84f,.59f,.84f,color);
                actorPart(x,y,z,0,-.29f,.58f,-.29f,.58f,.24f,.58f,0x7fc640);
            }else{
                float h=.13f+stage*(k==0?.23f:.1f);
                if(k==2&&stage==3){
                    actorPart(x,y,z,0,-.37f,0,-.37f,.74f,.57f,.74f,color);
                    actorPart(x,y,z,0,-.08f,.57f,-.08f,.16f,.15f,.16f,0x39772d);
                }else for(int j=0;j<(near?4:1);j++){
                    float a=1.5708f*j;
                    actorPart(x,y,z,a,-.25f,0,-.25f,.12f,h,.12f,k==0&&stage==3?color:0x669c34);
                    if(stage>=2)actorPart(x,y,z,a,-.3f,k==1?.02f:h-.04f,-.3f,.23f,k==0?.22f:.15f,.23f,stage==3?color:0xb6d64d);
                }
            }
        }
    }
    void drawVegetation(){
        int px=(int)Math.floor(world.x),pz=(int)Math.floor(world.z),drawn=0;
        for(int x=Math.max(1,px-12);x<Math.min(world.width-1,px+13);x++)
            for(int z=Math.max(1,pz-12);z<Math.min(world.depth-1,pz+13);z++){
                long hash=(world.seed^(x*73856093L)^(z*19349663L))*0x9E3779B97F4A7C15L;
                hash^=hash>>>32;
                if((hash&(lightEffects?31:15))!=0||drawn>=64)continue;
                if(!frustum.intersects(x-1,world.y-10,z-1,x+2,world.y+11,z+2))continue;
                int top=-1;
                for(int y=World.H-2;y>=World.SEA;y--)if(world.get(x,y,z)==1&&world.get(x,y+1,z)==0){top=y;break;}
                if(top<0||Math.abs(top+1-world.y)>9||world.home.reserved(world,x,top,z)||world.garden.plots.containsKey(world.idx(x,top,z)))continue;
                float bx=x+.32f+((hash>>>8)&7)*.035f,bz=z+.32f+((hash>>>12)&7)*.035f;
                int kind=(int)((hash>>>20)&7);
                if(kind==0){
                    // A tiny mushroom, with a contrasting cap.
                    cube(bx,top+1,bz,.10f,.16f,.10f,9);
                    cube(bx-.06f,top+1.14f,bz-.06f,.22f,.09f,.22f,7);
                }else if(kind<=2){
                    // A flower on a thin stem with a bright bloom.
                    cube(bx+.04f,top+1,bz+.04f,.055f,.29f,.055f,6);
                    cube(bx-.025f,top+1.26f,bz-.025f,.18f,.13f,.18f,kind==1?11:12);
                }else{
                    // Two thin, offset blades of grass.
                    cube(bx,top+1,bz,.045f,.20f,.045f,6);
                    cube(bx+.10f,top+1,bz+.08f,.045f,.14f,.045f,6);
                }
                drawn++;
            }
    }
    final FloatBuffer outlineBuffer=ByteBuffer.allocateDirect(24*6*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    void outline(int[] hit){
        if(hit==null)return;
        outlineBuffer.clear();
        for(int[] edge:EDGES)for(int vertex:edge){
            outlineBuffer.put(hit[0]+((vertex&1)==0?-.004f:1.004f));
            outlineBuffer.put(hit[1]+((vertex&2)==0?-.004f:1.004f));
            outlineBuffer.put(hit[2]+((vertex&4)==0?-.004f:1.004f));
            outlineBuffer.put((11*32+16f)/2048);outlineBuffer.put(.5f);outlineBuffer.put(1f);
        }
        outlineBuffer.position(0);GLES20.glVertexAttribPointer(pos,3,GLES20.GL_FLOAT,false,24,outlineBuffer);
        outlineBuffer.position(3);GLES20.glVertexAttribPointer(uv,2,GLES20.GL_FLOAT,false,24,outlineBuffer);
        outlineBuffer.position(5);GLES20.glVertexAttribPointer(light,1,GLES20.GL_FLOAT,false,24,outlineBuffer);
        GLES20.glLineWidth(2);GLES20.glDrawArrays(GLES20.GL_LINES,0,24);
    }

}

