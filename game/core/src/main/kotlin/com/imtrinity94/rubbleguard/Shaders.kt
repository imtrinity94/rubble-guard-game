package com.imtrinity94.rubbleguard

import com.badlogic.gdx.graphics.glutils.ShaderProgram

private const val HEAD = "#ifdef GL_ES\nprecision highp float;\n#endif\nvarying vec4 v_color;varying vec2 v_texCoords;uniform sampler2D u_texture;\n"
private const val VERTEX = """attribute vec4 a_position;attribute vec4 a_color;attribute vec2 a_texCoord0;uniform mat4 u_projTrans;varying vec4 v_color;varying vec2 v_texCoords;
void main(){v_color=a_color;v_color.a=v_color.a*(255.0/254.0);v_texCoords=a_texCoord0;gl_Position=u_projTrans*a_position;}"""

fun shader(body: String): ShaderProgram { val s = ShaderProgram(VERTEX, HEAD + body); check(s.isCompiled) { s.log }; return s }

/** Water: two sets of ripples drifting over each other, darker in the deep, with bright crests. */
const val WATER_SHADER = """uniform float u_time;
void main(){vec2 p=v_texCoords*1.5;vec2 q=p+vec2(sin(p.y*9.0+u_time*.7),cos(p.x*8.0+u_time*.6))*.018;
float a=texture2D(u_texture,q*1.3+vec2(u_time*.018,u_time*.011)).r;float b=texture2D(u_texture,q*1.7-vec2(u_time*.014,-u_time*.017)).g;float d=texture2D(u_texture,p*.6+u_time*.004).b;
float c=a*b*1.1+a*a*.10+b*b*.08;vec3 w=mix(vec3(.05,.15,.18),vec3(.10,.26,.29),d);gl_FragColor=vec4(w+vec3(.30,.44,.44)*min(c,.8),1.0)*v_color;}"""

/** Soft blur along one direction. */
const val BLUR_SHADER = """uniform vec2 u_step;
void main(){vec4 c=texture2D(u_texture,v_texCoords)*.227;c+=(texture2D(u_texture,v_texCoords+u_step*1.385)+texture2D(u_texture,v_texCoords-u_step*1.385))*.316;c+=(texture2D(u_texture,v_texCoords+u_step*3.231)+texture2D(u_texture,v_texCoords-u_step*3.231))*.0703;gl_FragColor=c;}"""

/** Keeps only what is bright once lit, for the glow round fire and lamps. */
const val BRIGHT_SHADER = """uniform sampler2D u_light;
void main(){vec3 c=texture2D(u_texture,v_texCoords).rgb*texture2D(u_light,v_texCoords).rgb*2.0;float m=max(c.r,max(c.g,c.b));gl_FragColor=vec4(c*smoothstep(.72,1.15,m),1.0);}"""

/** Puts the picture together: scene, light, glow, sandstorm, darkened edges, and the old newsreel look. */
const val FINAL_SHADER = """uniform sampler2D u_light;uniform sampler2D u_glow;uniform sampler2D u_noise;uniform float u_time;uniform float u_sand;uniform float u_sepia;uniform float u_hurt;uniform vec2 u_size;uniform vec3 u_eye[2];
void main(){vec2 p=v_texCoords;vec3 c=texture2D(u_texture,p).rgb*texture2D(u_light,p).rgb*2.0;c+=texture2D(u_glow,p).rgb*.75;
if(u_sand>0.0){vec2 w=p*u_size;float n=texture2D(u_noise,w/900.0+vec2(-u_time*.35,u_time*.03)).b*.6+texture2D(u_noise,w/380.0+vec2(-u_time*.7,0.0)).b*.4;float far=min(distance(w,u_eye[0].xy)/u_eye[0].z,distance(w,u_eye[1].xy)/u_eye[1].z);
float f=u_sand*(.12+.86*smoothstep(.35,1.1,far))*(.78+.4*n);c=mix(c,vec3(.72,.55,.34)*(.62+.6*n),clamp(f,0.0,.97));}
vec2 e=p-.5;c*=1.0-dot(e,e)*.55;c=mix(c,vec3(.75,.08,.04),u_hurt*dot(e,e)*1.6);c=c/max(1.0,mix(1.0,max(c.r,max(c.g,c.b)),.35));c=clamp(c,0.0,1.0);c=c*c*(3.0-2.0*c)*.35+c*.65;
if(u_sepia>0.0){float g=dot(c,vec3(.35,.5,.15));float s=.93+.07*sin(p.y*u_size.y*1.6)+.05*(fract(sin(dot(p*u_size+u_time,vec2(12.9,78.2)))*43758.5)-.5);c=vec3(g*1.12,g*.96,g*.74)*s;}
gl_FragColor=vec4(c,1.0);}"""
