package de.meiapps.meicraft;

import android.graphics.*;
import android.opengl.GLUtils;
import static android.opengl.GLES20.*;
import java.util.*;
import java.nio.*;

/** Depth-tested faces. The GPU animates the water without changing the voxel mesh. */
final class ArtRenderer {
    final FloatBuffer vertices=ByteBuffer.allocateDirect(80).order(ByteOrder.nativeOrder()).asFloatBuffer();
    final LinkedHashMap<WorldArt.Mark,Integer> textures=new LinkedHashMap<>(32,.75f,true);
    int program,pos,uv,mode,tint,clock,matrix;
    void init(){
        textures.clear();
        program=glCreateProgram();
        glAttachShader(program,VoxelRenderer.shader(GL_VERTEX_SHADER,
            "attribute vec3 p;attribute vec2 tc;uniform mat4 m;varying vec2 v;void main(){v=tc;gl_Position=m*vec4(p,1.);}"));
        glAttachShader(program,VoxelRenderer.shader(GL_FRAGMENT_SHADER,
            "precision mediump float;varying vec2 v;uniform sampler2D imageTex;uniform float t,mode;uniform vec3 tint;"+
            "void main(){if(mode<0.5){gl_FragColor=texture2D(imageTex,v);return;}"+
            "vec2 q=v*2.-1.;float r=length(q);float edge=max(abs(q.x),abs(q.y));"+
            "float wave=sin(16.*r-t*3.+sin(6.*q.y+t)+cos(7.*q.x-t));"+
            "float rim=smoothstep(.78,1.,edge);float activeGate=step(1.5,mode);"+
            "vec3 c=mix(vec3(.08,.47,.77),tint,.72*activeGate);"+
            "float glow=activeGate*(.16+.14*wave+.33*rim);"+
            "vec2 dots=fract(vec2(v.x*13.,v.y*7.+t*.55+sin(floor(v.x*13.)*41.)))-.5;"+
            "glow+=activeGate*(1.-smoothstep(.0,.08,length(dots)));"+
            "float a=.31+.4*activeGate+.19*rim;gl_FragColor=vec4((c+glow)*a,a);}"));
        glLinkProgram(program);pos=glGetAttribLocation(program,"p");uv=glGetAttribLocation(program,"tc");
        mode=glGetUniformLocation(program,"mode");clock=glGetUniformLocation(program,"t");
        tint=glGetUniformLocation(program,"tint");matrix=glGetUniformLocation(program,"m");
    }
    int texture(WorldArt.Mark m){
        Integer id=textures.get(m);if(id!=null)return id;
        int[] buf=new int[1];
        if(textures.size()>=48){
            Iterator<Integer> it=textures.values().iterator();buf[0]=it.next();it.remove();glDeleteTextures(1,buf,0);
        }
        Bitmap b=Bitmap.createBitmap(512,128,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        if(m.framed){
            canvas.drawColor(0xff673a22);
            p.setColor(0xffffcc74);canvas.drawRect(5,5,507,123,p);
            p.setColor(0xff24393f);canvas.drawRect(10,10,502,118,p);
        }
        p.setTypeface(Typeface.create(Typeface.SANS_SERIF,Typeface.BOLD_ITALIC));
        p.setTextAlign(Paint.Align.CENTER);p.setTextSize(100);
        p.setTextScaleX(Math.min(1,460/Math.max(1,p.measureText(m.name))));
        p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(12);
        p.setColor(Color.BLACK);canvas.drawText(m.name,256,98,p);
        p.setStyle(Paint.Style.FILL);p.setColor(WorldArt.COLORS[m.color]);canvas.drawText(m.name,256,98,p);
        glGenTextures(1,buf,0);glBindTexture(GL_TEXTURE_2D,buf[0]);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
        GLUtils.texImage2D(GL_TEXTURE_2D,0,b,0);b.recycle();textures.put(m,buf[0]);return buf[0];
    }
    void draw(World w,float[] transform){
        if(w.art.marks.isEmpty())return;
        glUseProgram(program);glUniformMatrix4fv(matrix,1,false,transform,0);
        glUniform1f(clock,System.nanoTime()%60000000000L*1e-9f);
        glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA);glDepthMask(false);
        glEnableVertexAttribArray(pos);glEnableVertexAttribArray(uv);
        for(WorldArt.Mark m:w.art.marks.values()){
            if(m.gate()||Math.abs(m.x-w.x)>24||Math.abs(m.z-w.z)>24||!m.valid(w))continue;
            int[] n=WorldArt.NORMAL[m.face];
            if(w.solid(m.x+n[0],m.y+n[1],m.z+n[2]))continue;
            glBindTexture(GL_TEXTURE_2D,texture(m));glUniform1f(mode,0);
            quad(m.x+.5f+n[0]*.504f,m.y+.5f+n[1]*.504f,m.z+.5f+n[2]*.504f,
                n[1]!=0?1:n[2],-n[0],n[1],.48f,.17f);
        }
        glDisable(GL_CULL_FACE);
        for(WorldArt.Mark m:w.art.gates){
            if(Math.abs(m.x-w.x)>55||Math.abs(m.z-w.z)>55)continue;
            int rgb=GameView.COLORS[m.type];
            glUniform3f(tint,Color.red(rgb)/255f,Color.green(rgb)/255f,Color.blue(rgb)/255f);
            glUniform1f(mode,w.art.pairs.containsKey(m)?2:1);
            if(m.flat())quad(m.centerX(),m.y+.5f,m.centerZ(),1,0,1,m.spanX()*.5f,m.spanZ()*.5f);
            else quad(m.centerX(),m.y-m.height*.5f,m.centerZ(),m.alongX()?1:0,m.alongX()?0:1,0,m.width*.5f,m.height*.5f);
        }
        glEnable(GL_CULL_FACE);glDepthMask(true);glDisable(GL_BLEND);
    }
    void quad(float x,float y,float z,int rx,int rz,int vertical,float width,float height){
        vertices.clear();
        for(int i=0;i<4;i++){
            int u=i%2,v=i/2;float a=(2*u-1)*width,b=(2*v-1)*height;
            vertices.put(x+a*rx).put(y+(vertical==0?b:0)).put(z+a*rz-b*vertical).put(u).put(1-v);
        }
        vertices.position(0);glVertexAttribPointer(pos,3,GL_FLOAT,false,20,vertices);
        vertices.position(3);glVertexAttribPointer(uv,2,GL_FLOAT,false,20,vertices);
        glDrawArrays(GL_TRIANGLE_STRIP,0,4);
    }
}

