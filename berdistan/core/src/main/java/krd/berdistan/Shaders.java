package krd.berdistan;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;

/** Shader sources (GLSL ES 3.00 / 3.30) and a tiny program wrapper. */
public final class Shaders {
    /** Sky colour in a direction, shared by the sky, the fog and the water so that they always match. */
    private static final String SKY =
            "uniform vec3 u_sunDir, u_zenith, u_horizon, u_glow, u_sunCol, u_amb;\nuniform float u_night, u_rain;\n"
            + "vec3 sky(vec3 d){ float h=max(d.y,0.0); vec3 c=mix(u_horizon,u_zenith,1.0-exp(-h*3.2));\n"
            + " float s=max(dot(d,u_sunDir),0.0); c+=u_glow*(pow(s,5.0)*0.55+pow(s,60.0)*0.5)*(1.0-u_rain)*exp(-h*1.6); return c; }\n"
            + "vec3 tone(vec3 c){ c*=0.82; c=(c*(2.51*c+0.03))/(c*(2.43*c+0.59)+0.14); return pow(clamp(c,0.0,1.0),vec3(0.4545)); }\n";
    private static final String SHADOW =
            "uniform highp sampler2DShadow u_shadow; uniform float u_shadowOn;\n"
            + "float shadow(vec4 sc,float dist){ if(u_shadowOn<0.5) return 1.0; vec3 p=sc.xyz*0.5+0.5; if(p.x<0.0||p.y<0.0||p.x>1.0||p.y>1.0||p.z>1.0) return 1.0;\n"
            + " float o=0.7/2048.0; float s=texture(u_shadow,p+vec3(-o,-o,0))+texture(u_shadow,p+vec3(o,-o,0))+texture(u_shadow,p+vec3(-o,o,0))+texture(u_shadow,p+vec3(o,o,0));\n"
            + " return mix(s*0.25,1.0,smoothstep(44.0,60.0,dist)); }\n";
    private static final String LIGHT =
            "uniform float u_torch;\n"
            + "vec3 lit(vec3 alb,vec3 n,float skyL,float blk,float ao,float sh){\n"
            + " float s=skyL*skyL*(0.35+0.65*skyL); float wrap=max(dot(n,u_sunDir2),0.0);\n"
            + " float side=0.78+0.22*n.y+0.07*abs(n.x);\n"
            + " vec3 l=u_amb*s*side*ao+u_sunCol*wrap*sh*smoothstep(0.6,1.0,skyL)*(0.55+0.45*ao);\n"
            + " float b=blk*blk*(0.4+0.6*blk); l+=vec3(1.5,0.86,0.42)*b*1.25*mix(ao,1.0,0.35)*u_torch;\n"
            + " l+=vec3(0.016,0.019,0.028)*ao; return alb*l; }\n";
    private static final String FOG = "uniform vec4 u_fog; uniform vec3 u_fogCol;\n"
            + "vec3 fogged(vec3 c,vec3 rel,float skyL){ float d=length(rel); if(u_fog.w>0.5){ float f=1.0-exp(-d*u_fog.y); return mix(c,u_fogCol,f); }\n"
            + " float f=smoothstep(u_fog.x*0.55,u_fog.x,length(rel.xz)); f=max(f,1.0-exp(-d*u_fog.y)); vec3 dir=rel/max(d,0.001); dir.y=max(dir.y,0.0); return mix(c,sky(dir),f*u_fog.z); }\n";

    /** Only plain float arithmetic: no array lookups (one Android driver draws the land wrong with them), branches or bit shifts. */
    static final String CHUNK_VERT =
            "layout(location=0) in vec4 a0; layout(location=1) in vec2 a1;\nuniform mat4 u_vp,u_shadowMat; uniform vec3 u_origin,u_camMod; uniform float u_time;\n"
            + "out vec3 v_uv; out vec3 v_light; out float v_tint; out vec3 v_rel; out vec4 v_sc; flat out float v_flag; flat out vec3 v_n;\n"
            + "void main(){ vec3 p=vec3(mod(a0.x,512.0),floor(a0.x/512.0)+mod(a0.y,32.0)*128.0,floor(a0.y/32.0))/16.0;\n"
            + " v_uv=vec3(mod(a0.z,32.0)/16.0,mod(floor(a0.z/32.0),32.0)/16.0,floor(a0.z/1024.0)+mod(a0.w,4.0)*64.0); float n=mod(floor(a0.w/4.0),8.0),fl=floor(a0.w/32.0); v_flag=fl;\n"
            + " v_n=vec3(step(n,1.5),step(1.5,n)*step(n,3.5),step(3.5,n)*step(n,5.5))*(mod(n,2.0)*2.0-1.0); v_n.y+=step(5.5,n);\n"
            + " v_light=vec3(mod(a1.x,256.0),floor(a1.x/256.0),mod(a1.y,256.0))/255.0; v_tint=floor(a1.y/256.0)/255.0;\n"
            + " vec3 r=p+u_origin; vec3 w=r+u_camMod;\n"
            + " float k=mod(fl,2.0)*mix(0.035,0.09,step(5.5,n)); r.x+=sin(u_time*1.7+w.x*1.3+w.z*0.7+w.y*0.5)*k; r.z+=cos(u_time*1.4+w.z*1.1+w.x*0.6)*k;\n"
            + " r.y+=mod(floor(fl/8.0),2.0)*step(0.05,fract(p.y))*(sin(u_time*1.6+w.x*0.9+w.z*0.5)+sin(u_time*1.1-w.z*1.1))*0.022;\n"
            + " v_rel=r; v_sc=u_shadowMat*vec4(r+v_n*0.06,1.0); gl_Position=u_vp*vec4(r,1.0); }\n";
    static final String CHUNK_FRAG =
            "in vec3 v_uv; in vec3 v_light; in float v_tint; in vec3 v_rel; in vec4 v_sc; flat in float v_flag; flat in vec3 v_n; out vec4 o;\n"
            + "uniform sampler2DArray u_tex; uniform vec3 u_sunDir2; uniform float u_time;\n" + SKY + SHADOW + LIGHT + FOG
            + "vec3 grass(float t){ vec3 dry=vec3(0.64,0.57,0.33),lush=vec3(0.36,0.53,0.22),cold=vec3(0.31,0.47,0.35); return t<0.59?mix(dry,lush,t/0.59):mix(lush,cold,(t-0.59)/0.41); }\n"
            + "void main(){ uint v_fl=uint(v_flag+0.5); vec3 uv=v_uv; if((v_fl&8u)!=0u) uv.y+=u_time*0.03; vec4 t=texture(u_tex,uv);\n"
            + "#ifdef CUTOUT\n if(t.a<0.45) discard;\n#endif\n"
            + " vec3 c=t.rgb; if((v_fl&2u)!=0u) c*=grass(v_tint)*1.12;\n"
            + " if((v_fl&4u)!=0u){ float g=1.0-smoothstep(0.02,0.09,max(max(c.r,c.g),c.b)-min(min(c.r,c.g),c.b)); c=mix(c,c*grass(v_tint)*1.12,g); }\n"
            + " c=pow(c,vec3(2.2)); float d=length(v_rel); float sh=dot(v_n,u_sunDir2)>0.0?shadow(v_sc,d):0.0;\n"
            + " vec3 l=(v_fl&16u)!=0u?c*1.75:lit(c,v_n,v_light.x,v_light.y,v_light.z,sh);\n"
            + " if((v_fl&1u)!=0u) l+=c*u_sunCol*pow(max(dot(normalize(v_rel),u_sunDir2),0.0),6.0)*0.35*sh*v_light.x;\n"
            + " o=vec4(tone(fogged(l,v_rel,v_light.x)),1.0); }\n";
    static final String WATER_FRAG =
            "in vec3 v_uv; in vec3 v_light; in float v_tint; in vec3 v_rel; in vec4 v_sc; flat in float v_flag; flat in vec3 v_n; out vec4 o;\n"
            + "uniform vec3 u_sunDir2,u_camMod; uniform float u_time; uniform sampler2DArray u_tex;\n" + SKY + SHADOW + LIGHT + FOG
            + "float wav(vec2 p){ return sin(p.x*1.7+u_time*1.3+sin(p.y*1.1+u_time*0.7))*0.5+sin(p.y*2.3-u_time*1.7+sin(p.x*1.9))*0.35+sin((p.x+p.y)*4.1+u_time*2.3)*0.15; }\n"
            + "void main(){ vec2 p=(v_rel+u_camMod).xz; float d=length(v_rel); vec3 V=v_rel/d; vec3 n=v_n;\n"
            + " if(v_n.y>0.5){ float e=0.12,a=wav(p); float k=0.055/(1.0+d*0.03); n=normalize(vec3((a-wav(p+vec2(e,0)))/e*k,1.0,(a-wav(p+vec2(0,e)))/e*k)); }\n"
            + " float under=dot(n,V)>0.0?1.0:0.0; if(under>0.5) n=-n; float sh=shadow(v_sc,d);\n"
            + " float fr=0.03+0.97*pow(1.0-max(dot(-V,n),0.0),5.0); vec3 R=reflect(V,n); R.y=abs(R.y);\n"
            + " vec3 deep=vec3(0.012,0.095,0.135),shallow=vec3(0.05,0.30,0.32); vec3 base=mix(shallow,deep,v_tint);\n"
            + " vec3 c=base*(u_amb*1.4+u_sunCol*0.5*sh)*v_light.x*v_light.x+base*vec3(1.4,0.9,0.5)*v_light.y*v_light.y;\n"
            + " vec3 refl=sky(R)*v_light.x*v_light.x; float sp=pow(max(dot(R,u_sunDir2),0.0),220.0)*sh*v_light.x; \n"
            + " c=mix(c,refl,fr*(1.0-under*0.6))+u_sunCol*sp*3.0; float al=mix(mix(0.62,0.93,v_tint),1.0,fr); c=fogged(c,v_rel,v_light.x);\n"
            + " float f=smoothstep(u_fog.x*0.55,u_fog.x,length(v_rel.xz)); o=vec4(tone(c),max(al,f)); }\n";
    static final String DEPTH_FRAG = "in vec3 v_uv; uniform sampler2DArray u_tex; void main(){ if(texture(u_tex,v_uv).a<0.45) discard; }\n";

    static final String ENT_VERT =
            "layout(location=0) in vec3 a_pos; layout(location=1) in vec3 a_uv; layout(location=2) in vec4 a_col; layout(location=3) in vec4 a_light; layout(location=4) in vec4 a_n;\n"
            + "uniform mat4 u_vp,u_shadowMat; out vec3 v_uv; out vec4 v_col; out vec4 v_light; out vec3 v_n; out vec3 v_rel; out vec4 v_sc;\n"
            + "void main(){ v_uv=a_uv; v_col=a_col; v_light=a_light; v_n=a_n.xyz*2.0-1.0; v_rel=a_pos; v_sc=u_shadowMat*vec4(a_pos+v_n*0.08,1.0); gl_Position=u_vp*vec4(a_pos,1.0); }\n";
    /** a_light: sky, block, glow, unused. */
    static final String ENT_FRAG =
            "in vec3 v_uv; in vec4 v_col; in vec4 v_light; in vec3 v_n; in vec3 v_rel; in vec4 v_sc; out vec4 o;\nuniform sampler2DArray u_tex; uniform vec3 u_sunDir2; uniform float u_soft;\n" + SKY + SHADOW + LIGHT + FOG
            + "void main(){ vec4 t=texture(u_tex,v_uv); if(u_soft<0.5&&t.a<0.45) discard; vec3 c=pow(t.rgb*v_col.rgb,vec3(2.2)); vec3 n=normalize(v_n);\n"
            + " vec3 l=lit(c,n,v_light.x,v_light.y,1.0,shadow(v_sc,length(v_rel))); l=mix(l,c*1.6,v_light.z); o=vec4(tone(fogged(l,v_rel,v_light.x)),u_soft>0.5?t.a*v_col.a:1.0); }\n";

    static final String FULL_VERT = "out vec2 v_p; void main(){ vec2 p=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2)); v_p=p; gl_Position=vec4(p*2.0-1.0,0.99999,1.0); }\n";
    static final String SKY_FRAG =
            "in vec2 v_p; out vec4 o; uniform mat4 u_inv; uniform vec3 u_moonDir,u_camMod; uniform float u_time,u_cloudY,u_dayT; uniform vec4 u_fog; uniform vec3 u_fogCol;\n" + SKY
            + "float h2(vec2 p){ p=fract(p*vec2(123.34,456.21)); p+=dot(p,p+45.32); return fract(p.x*p.y); }\n"
            + "float vn(vec2 p){ vec2 i=floor(p),f=fract(p); f=f*f*(3.0-2.0*f); return mix(mix(h2(i),h2(i+vec2(1,0)),f.x),mix(h2(i+vec2(0,1)),h2(i+vec2(1,1)),f.x),f.y); }\n"
            + "float fb(vec2 p){ return vn(p)*0.5+vn(p*2.1+3.0)*0.27+vn(p*4.3+7.0)*0.15+vn(p*9.1)*0.08; }\n"
            + "void main(){ vec4 q=u_inv*vec4(v_p*2.0-1.0,1.0,1.0); vec3 d=normalize(q.xyz/q.w); if(u_fog.w>0.5){ o=vec4(tone(u_fogCol),1.0); return; }\n"
            + " vec3 c=sky(d);\n"
            + " if(u_night>0.01&&d.y>0.0){ vec3 a=d; float an=u_dayT*6.2832; a.xy=mat2(cos(an),-sin(an),sin(an),cos(an))*a.xy; vec3 g=floor(a*95.0); float s=h2(g.xy+g.z*7.13); vec3 f=fract(a*95.0)-0.5;\n"
            + "  float st=step(0.9915,s)*smoothstep(0.42,0.0,length(f))*(0.6+0.4*sin(u_time*2.0+s*900.0)); c+=vec3(0.85,0.92,1.0)*st*u_night*1.3*smoothstep(0.0,0.2,d.y)*(1.0-u_rain);\n"
            + "  float mw=fb(a.xy*5.0+a.z*3.0)*exp(-pow(dot(a,normalize(vec3(0.3,0.5,0.8)))*3.2,2.0)); c+=vec3(0.09,0.10,0.17)*mw*u_night*(1.0-u_rain)*smoothstep(0.0,0.3,d.y); }\n"
            + " float su=dot(d,u_sunDir); c+=vec3(1.0,0.85,0.55)*smoothstep(0.9988,0.9992,su)*5.0*(1.0-u_rain)*(1.0-u_night);\n"
            + " float mo=dot(d,u_moonDir); if(mo>0.9985){ vec2 mp=(d.xz-u_moonDir.xz)*40.0; float cr=vn(mp*3.0)*0.35; float ph=smoothstep(-0.2,0.4,dot(mp,vec2(0.7,0.4))+0.9); c=mix(c,vec3(0.95,0.94,0.86)*(1.0-cr)*ph*0.9+c*0.3,smoothstep(0.9985,0.9989,mo)*u_night*(1.0-u_rain)); }\n"
            + " if(d.y>0.015){ vec2 cp=(d.xz/d.y*u_cloudY+u_camMod.xz)*0.0042+u_time*0.0022; float n=fb(cp); float cov=mix(0.52,0.22,u_rain); float k=smoothstep(cov,cov+0.22,n); if(k>0.0){ float n2=fb(cp+u_sunDir.xz*0.12); float li=clamp(0.62+(n-n2)*3.0,0.25,1.2);\n"
            + "  vec3 cc=(u_amb*1.05+u_sunCol*0.55*li)*mix(1.0,0.45,u_rain)+u_glow*pow(max(su,0.0),4.0)*0.4; c=mix(c,cc,k*smoothstep(0.015,0.16,d.y)*0.92); } }\n"
            + " o=vec4(tone(c),1.0); }\n";
    static final String BRIGHT_FRAG = "in vec2 v_p; out vec4 o; uniform sampler2D u_src; uniform vec2 u_px; void main(){ vec3 c=vec3(0); for(int i=0;i<4;i++) c+=texture(u_src,v_p+vec2(float(i&1)*2.0-1.0,float(i>>1)*2.0-1.0)*u_px).rgb; c*=0.25; float l=max(max(c.r,c.g),c.b); o=vec4(c*smoothstep(0.78,1.0,l),1.0); }\n";
    static final String BLUR_FRAG = "in vec2 v_p; out vec4 o; uniform sampler2D u_src; uniform vec2 u_px; void main(){ vec3 c=texture(u_src,v_p).rgb*0.227; c+=(texture(u_src,v_p+u_px*1.385).rgb+texture(u_src,v_p-u_px*1.385).rgb)*0.316; c+=(texture(u_src,v_p+u_px*3.231).rgb+texture(u_src,v_p-u_px*3.231).rgb)*0.0703; o=vec4(c,1.0); }\n";
    static final String POST_FRAG = "in vec2 v_p; out vec4 o; uniform sampler2D u_src,u_bloom; uniform vec4 u_over; uniform float u_time,u_wet,u_bloomK; void main(){ vec2 p=v_p; if(u_wet>0.5) p+=vec2(sin(p.y*22.0+u_time*2.2),cos(p.x*19.0+u_time*1.9))*0.0028; vec3 c=texture(u_src,p).rgb; if(u_bloomK>0.0) c+=texture(u_bloom,p).rgb*u_bloomK;\n"
            + " vec2 q=v_p-0.5; float v=dot(q,q); float g=dot(c,vec3(0.3,0.59,0.11)); c=mix(vec3(g),c,1.08); c*=1.0-v*0.38; c=mix(c,u_over.rgb,u_over.a*(0.25+v*2.2)); o=vec4(c,1.0); }\n";
    static final String UI_VERT = "in vec4 a_position; in vec4 a_color; in vec2 a_texCoord0; uniform mat4 u_projTrans; out vec4 v_c; out vec2 v_t; void main(){ v_c=a_color; v_c.a=v_c.a*(255.0/254.0); v_t=a_texCoord0; gl_Position=u_projTrans*a_position; }\n";
    static final String UI_FRAG = "in vec4 v_c; in vec2 v_t; uniform sampler2D u_texture; out vec4 o; void main(){ o=v_c*texture(u_texture,v_t); }\n";

    public static String header() { return Gdx.app.getType() == Application.ApplicationType.Android ? "#version 300 es\nprecision highp float; precision highp int; precision highp sampler2DArray;\n" : "#version 330 core\n"; }

    private final int program;
    private final java.util.HashMap<String, Integer> loc = new java.util.HashMap<>();
    private static final float[] M = new float[16];

    public Shaders(String vert, String frag, String defines) {
        GL20 gl = Gdx.gl;
        program = gl.glCreateProgram();
        int v = compile(GL20.GL_VERTEX_SHADER, header() + vert), f = compile(GL20.GL_FRAGMENT_SHADER, header() + defines + frag);
        gl.glAttachShader(program, v); gl.glAttachShader(program, f); gl.glLinkProgram(program);
        java.nio.IntBuffer ok = com.badlogic.gdx.utils.BufferUtils.newIntBuffer(16);
        gl.glGetProgramiv(program, GL20.GL_LINK_STATUS, ok);
        if (ok.get(0) == 0) throw new IllegalStateException("link: " + gl.glGetProgramInfoLog(program));
        gl.glDeleteShader(v); gl.glDeleteShader(f);
    }
    private static int compile(int type, String src) {
        GL20 gl = Gdx.gl; int s = gl.glCreateShader(type);
        gl.glShaderSource(s, src); gl.glCompileShader(s);
        java.nio.IntBuffer ok = com.badlogic.gdx.utils.BufferUtils.newIntBuffer(16);
        gl.glGetShaderiv(s, GL20.GL_COMPILE_STATUS, ok);
        if (ok.get(0) == 0) throw new IllegalStateException("shader: " + gl.glGetShaderInfoLog(s) + "\n" + src);
        return s;
    }
    private int at(String n) { Integer i = loc.get(n); if (i == null) { i = Gdx.gl.glGetUniformLocation(program, n); loc.put(n, i); } return i; }
    public Shaders use() { Gdx.gl.glUseProgram(program); return this; }
    public Shaders set(String n, float v) { int l = at(n); if (l >= 0) Gdx.gl.glUniform1f(l, v); return this; }
    public Shaders set(String n, int v) { int l = at(n); if (l >= 0) Gdx.gl.glUniform1i(l, v); return this; }
    public Shaders set(String n, float a, float b) { int l = at(n); if (l >= 0) Gdx.gl.glUniform2f(l, a, b); return this; }
    public Shaders set(String n, float a, float b, float c) { int l = at(n); if (l >= 0) Gdx.gl.glUniform3f(l, a, b, c); return this; }
    public Shaders set(String n, float[] v) { return set(n, v[0], v[1], v[2]); }
    public Shaders set(String n, float a, float b, float c, float d) { int l = at(n); if (l >= 0) Gdx.gl.glUniform4f(l, a, b, c, d); return this; }
    public Shaders set(String n, com.badlogic.gdx.math.Matrix4 m) { int l = at(n); if (l >= 0) { System.arraycopy(m.val, 0, M, 0, 16); Gdx.gl.glUniformMatrix4fv(l, 1, false, M, 0); } return this; }
    public void dispose() { Gdx.gl.glDeleteProgram(program); }
}
