// the gate on the start page: files fly through a ring of light, dangerous ones are stopped until they are fixed.
// plain WebGL 2, so the website needs no library

const RADIUS = 1.5;
const CARD = [0.44, 0.54];
const SPEED = 2.7;
const HOLD = 2.9;
const FIXED = 1.9;
const LOOP = 19;

// when a file reaches the gate, its lane, and what is wrong with it
const FILES = [
  { at: 0.7, y: 0.1, z: 0, icon: 'text' },
  { at: 2.4, y: 0, z: 0, icon: 'spark', problem: 'Hidden AI instruction' },
  { at: 6.7, y: 0.42, z: -0.5, icon: 'text' },
  { at: 7.2, y: -0.4, z: 0.35, icon: 'box' },
  { at: 8.9, y: 0, z: 0, icon: 'key', problem: 'Leaked password' },
  { at: 13.1, y: -0.35, z: -0.45, icon: 'box' },
  { at: 13.6, y: 0.4, z: 0.3, icon: 'text' },
  { at: 15.3, y: 0, z: 0, icon: 'plug', problem: 'Unknown AI tool' },
];

const ICONS = {
  text: 'M6 3h8l4 4v14H6zM14 3v4h4M9 12h6M9 16h6',
  spark: 'M12 3l1.9 5.6 5.6 1.9-5.6 1.9L12 18l-1.9-5.6-5.6-1.9 5.6-1.9zM19 16v4M17 18h4',
  key: 'M12.2 15a4.2 4.2 0 1 1-8.4 0 4.2 4.2 0 0 1 8.4 0zM11 12l8.5-8.5M16 7l3 3',
  plug: 'M9 3v5M15 3v5M6.5 8h11v3.5a5.5 5.5 0 0 1-11 0zM12 17v4',
  box: 'M12 3l8 4.5v9L12 21l-8-4.5v-9zM4 7.5l8 4.5 8-4.5M12 12v9',
  check: 'M4.5 12.5l5 5L20 7',
};

const NOISE = `
float hash(vec2 p){p=fract(p*vec2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
float noise(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);
  return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);}
float fbm(vec2 p){float v=0.,a=.5;for(int i=0;i<4;i++){v+=a*noise(p);p=p*2.03+7.1;a*=.5;}return v;}
vec3 fire(float k){return mix(mix(vec3(1.,.14,.42),vec3(1.,.5,.16),smoothstep(0.,.55,k)),vec3(1.,.84,.5),smoothstep(.55,1.,k));}
const vec3 RED=vec3(1.,.07,.2);`;

const FULL = `out vec2 uv;void main(){uv=vec2((gl_VertexID<<1)&2,gl_VertexID&2);gl_Position=vec4(uv*2.-1.,0,1);}`;

const PROGRAMS = {
  back: [FULL, `in vec2 uv;uniform vec2 center;uniform float aspect,time,alert,flash;${NOISE}
    void main(){vec2 p=(uv*2.-1.-center)*vec2(aspect,1.);float d=length(p);float n=fbm(p*1.3+vec2(-time*.09,time*.03));
      vec3 warm=mix(vec3(.36,.11,.09),vec3(.5,.02,.07),alert);
      vec3 c=vec3(.021,.012,.026)+warm*exp(-d*d*.75)*(.35+n*.9)*.62;
      c+=vec3(.2,.02,.12)*exp(-dot(p-vec2(1.5,-.2),p-vec2(1.5,-.2))*.7)*(.4+n)*.55;
      c+=vec3(.08,.035,.2)*exp(-dot(p-vec2(-1.8,-.7),p-vec2(-1.8,-.7))*.8)*(.4+n)*.6;
      color=vec4(c+vec3(1.,.5,.2)*flash*exp(-d*d*.35),1.);}`],
  ring: [`uniform mat4 view;uniform vec3 shape;uniform float squash;out float a;out vec3 n,w;const float T=6.2831853;
    void main(){int i=gl_VertexID/6,c=gl_VertexID%6;int s=i%160,q=i/160;
      vec2 o=c==0?vec2(0,0):c==1||c==3?vec2(1,0):c==2||c==5?vec2(0,1):vec2(1,1);
      a=(float(s)+o.x)/160.*T;float b=(float(q)+o.y)/12.*T;
      vec3 out3=vec3(0,cos(a),sin(a));n=normalize(out3*cos(b)+vec3(1,0,0)*sin(b));
      w=out3*shape.x+n*vec3(squash,1,1)*shape.y;gl_Position=view*vec4(w,1);}`,
    `in float a;in vec3 n,w;uniform vec3 shape,eye;uniform float time,alert,power;${NOISE}
    void main(){if(shape.z>0.){float k=fract(a/6.2831853*shape.z+time*.035);if(k>.62)discard;}
      float b=a-time*.8,g=a*3.+time*.7;float flow=noise(vec2(cos(b),sin(b))*2.3+time*.3+9.)*.6+noise(vec2(cos(g),sin(g))*2.+time*.6+5.)*.4;
      vec3 c=mix(fire(w.y/shape.x*.5+.55),RED,alert);
      float core=pow(max(dot(n,normalize(eye-w)),0.),1.6);
      c=mix(c,vec3(1.,.95,.86),core*(shape.z>0.?.0:.62)*(1.-alert*.45));
      color=vec4(c*(.75+flow*.95)*power,1.);}`],
  veil: [`uniform mat4 view;out vec2 p;void main(){p=vec2(gl_VertexID&1,gl_VertexID>>1)*2.-1.;gl_Position=view*vec4(0,p*${RADIUS.toFixed(2)},1);}`,
    `in vec2 p;uniform float time,alert,hit;uniform vec2 where;${NOISE}
    void main(){float r=length(p);if(r>1.)discard;
      float n=fbm(p/max(r,.001)*1.3+p*1.4-time*vec2(.22,.31)+fbm(p*2.6+time*.16));
      float e=pow(r,5.)*.62+n*n*.34*smoothstep(.1,1.,r)+.022;
      float d=length(p-where);e+=hit*exp(-d*2.6)*(.36+.36*sin(d*26.-time*13.));
      vec3 c=mix(fire(p.y*.35+.45),RED*1.15,alert);color=vec4(c*max(e,0.),1.);}`],
  file: [`uniform mat4 view;uniform vec3 at;uniform vec2 size;uniform float yaw,layer;out vec2 p;out vec3 w;
    void main(){p=vec2(gl_VertexID&1,gl_VertexID>>1)*2.-1.;vec3 q=vec3(p*size*1.06,-layer*.012);
      w=at+vec3(q.x*cos(yaw)+q.z*sin(yaw),q.y,-q.x*sin(yaw)+q.z*cos(yaw));gl_Position=view*vec4(w,1);}`,
    `in vec2 p;in vec3 w;uniform vec2 size;uniform sampler2D icon,tick;uniform float bad,done,alpha,layer,time;
    void main(){vec2 q=p*size*1.06;float r=.105;vec2 b=abs(q)-size+r;float d=length(max(b,0.))+min(max(b.x,b.y),0.)-r;
      float aa=fwidth(d)+.0001;float m=1.-smoothstep(-aa,aa*.2,d);if(m<.02)discard;
      float in2=smoothstep(-.02,.02,w.x);float g=clamp((q.y/size.y-q.x/size.x)*.25+.5,0.,1.);
      vec3 grey=mix(vec3(.10,.075,.12),vec3(.25,.2,.28),g);vec3 red=mix(vec3(.62,.02,.12),vec3(1.,.2,.3),g);
      vec3 gold=mix(vec3(1.,.36,.2),vec3(1.,.74,.36),g);vec3 mended=mix(vec3(.55,.42,.5),vec3(.98,.9,.92),g);
      vec3 c=mix(mix(mix(grey,red,bad),mended,done*(1.-in2)),gold,in2);
      if(layer>0.){c*=.34;}else{
        vec2 t=vec2(p.x*.5+.5,.5-p.y*.5);float i=mix(texture(icon,t).a,texture(tick,t).a,done);
        c=mix(c,mix(vec3(1.),vec3(.5,.05,.24),done*(1.-in2)),i);
        c+=vec3(1.,.9,.85)*smoothstep(.02,0.,abs(d+.012))*.4;}
      c+=vec3(1.,.72,.36)*3.2*exp(-abs(w.x)*34.);color=vec4(c,m*alpha);}`],
  dust: [`uniform mat4 view;uniform vec3 eye;uniform float time,alert,thick;out vec4 tint;out vec2 s;
    float h(float n){return fract(sin(n)*43758.5453);}
    void main(){float i=float(gl_InstanceID);vec2 c=vec2(gl_VertexID&1,gl_VertexID>>1);
      float k=fract(h(i*1.7)+time*(.035+.07*h(i*3.1)));float x=mix(-8.,8.,k);float len=.12+.62*h(i*5.3);x+=c.x*len;
      float r=.12+3.1*sqrt(h(i*7.9)),a=h(i*9.7)*6.2831853+x*.05;
      float narrow=min(r,${RADIUS.toFixed(2)}*.9*sqrt(h(i*7.9))+.05);r=mix(narrow,r,smoothstep(.1,3.4,abs(x)));
      vec3 w=vec3(x,cos(a)*r,sin(a)*r);vec3 side=normalize(cross(vec3(1,0,0),eye-w));w+=side*(c.y-.5)*thick*(.6+h(i*2.3));
      float after=smoothstep(-.3,.3,x);vec3 col=mix(vec3(.34,.24,.46),mix(vec3(1.,.52,.18),vec3(1.,.2,.45),h(i*4.1)),after);
      col=mix(col,vec3(1.,.1,.2),alert*(1.-after)*.6);
      float fade=smoothstep(0.,.1,k)*smoothstep(1.,.85,k)*smoothstep(.25,1.3,length(eye-w));
      tint=vec4(col*(after*.9+.38),fade);s=c;gl_Position=view*vec4(w,1);}`,
    `in vec4 tint;in vec2 s;void main(){vec2 q=clamp(s,0.,1.);float e=smoothstep(0.,.5,q.x)*(1.-smoothstep(.85,1.,q.x))*(1.-abs(q.y*2.-1.));color=vec4(tint.rgb*tint.a*e*1.5,1.);}`],
  sparks: [`uniform mat4 view;uniform vec3 at,eye;uniform float age;out float f;out vec2 s;float h(float n){return fract(sin(n)*43758.5453);}
    void main(){float i=float(gl_InstanceID)+1.;vec2 c=vec2(gl_VertexID&1,gl_VertexID>>1);float z=h(i*3.3)*2.-1.,a=h(i*1.9)*6.2831853;
      vec3 d=normalize(vec3(-.25-h(i*6.1)*1.1,sqrt(1.-z*z)*cos(a),sqrt(1.-z*z)*sin(a)));float v=.7+2.6*h(i*8.3);float t=max(age-c.x*.05,0.);
      vec3 w=at+vec3(0.,(h(i*2.7)-.5)*.9,(h(i*5.1)-.5)*.2)+d*v*(1.-exp(-t*2.4))/2.4*1.7-vec3(0,1.1,0)*t*t;
      vec3 side=normalize(cross(d,eye-w));w+=side*(c.y-.5)*.02;f=max(1.-age/(.7+.7*h(i*4.7)),0.);s=c;gl_Position=view*vec4(w,1);}`,
    `in float f;in vec2 s;void main(){vec2 q=clamp(s,0.,1.);float e=(1.-abs(q.y*2.-1.))*(1.-q.x*.8);color=vec4(mix(vec3(1.,.12,.2),vec3(1.,.8,.5),f)*f*e*2.6,1.);}`],
  blur: [FULL, `in vec2 uv;uniform sampler2D image;uniform vec2 step1;uniform float cut;
    void main(){vec3 c=texture(image,uv).rgb*.227;
      c+=(texture(image,uv+step1*1.385).rgb+texture(image,uv-step1*1.385).rgb)*.316;
      c+=(texture(image,uv+step1*3.231).rgb+texture(image,uv-step1*3.231).rgb)*.0703;
      color=vec4(max(c-cut,0.),1.);}`],
  final: [FULL, `in vec2 uv;uniform sampler2D image,b1,b2,b3;uniform float time,fade;${NOISE}
    void main(){vec3 c=texture(image,uv).rgb+texture(b1,uv).rgb*.5+texture(b2,uv).rgb*.62+texture(b3,uv).rgb*.85;
      c=1.-exp(-c*1.18);c=pow(c,vec3(.92));vec2 v=uv-.5;c*=1.-dot(v,v)*.55;
      c=mix(c,vec3(.0353,.0235,.0431),fade);color=vec4(c+(hash(uv*917.+time)-.5)/200.,1.);}`],
};

const multiply = (a, b) => {
  const out = new Float32Array(16);
  for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++) for (let k = 0; k < 4; k++) out[c * 4 + r] += a[k * 4 + r] * b[c * 4 + k];
  return out;
};
const minus = (a, b) => a.map((v, i) => v - b[i]);
const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
const dot = (a, b) => a.reduce((sum, v, i) => sum + v * b[i], 0);
const unit = a => a.map(v => v / Math.hypot(...a));
const clamp = (v, low = 0, high = 1) => Math.min(high, Math.max(low, v));
export const smooth = (a, b, v) => { const t = clamp((v - a) / (b - a)); return t * t * (3 - 2 * t); };
export const mix = (a, b, t) => a + (b - a) * t;

function camera({ eye, target, fov, shift }, aspect) {
  const f = 1 / Math.tan(fov / 2), near = 0.05, far = 60;
  const z = unit(minus(eye, target)), x = unit(cross([0, 1, 0], z)), y = cross(z, x);
  const look = [x[0], y[0], z[0], 0, x[1], y[1], z[1], 0, x[2], y[2], z[2], 0, -dot(x, eye), -dot(y, eye), -dot(z, eye), 1];
  return multiply([f / aspect, 0, 0, 0, 0, f, 0, 0, -shift[0], -shift[1], (far + near) / (near - far), -1, 0, 0, 2 * far * near / (near - far), 0], look);
}

function project(view, [x, y, z]) {
  const w = view[3] * x + view[7] * y + view[11] * z + view[15];
  return [(view[0] * x + view[4] * y + view[8] * z + view[12]) / w, (view[1] * x + view[5] * y + view[9] * z + view[13]) / w, w];
}

// where a file is at a moment, and how far its repair is
function state(file, time) {
  const t = time - file.at;
  if (!file.problem) return { x: t * SPEED, bad: 0, done: 0, stopped: -1 };
  const stop = -CARD[0] - 0.1, brake = 0.55;
  if (t < 0) return { x: stop - (-t > brake ? SPEED * (brake / 2 - t - brake) : SPEED * t * t / (2 * brake)), bad: 0, done: 0, stopped: -1 };
  const free = Math.max(t - HOLD, 0);
  return {
    x: stop + Math.exp(-t * 7) * Math.sin(t * 42) * 0.07 + (free < 0.45 ? 3 * free * free : 0.6075 + SPEED * (free - 0.45)),
    bad: smooth(0, 0.08, t) * (1 - smooth(FIXED, FIXED + 0.3, t)), done: smooth(FIXED, FIXED + 0.35, t), stopped: t,
  };
}

/**
 * Draws the gate into a canvas. Returns null when the browser can't do it.
 * pose(time, aspect) gives the camera, label(info) gets the place of a stopped file.
 */
export function createGate(canvas, { pose, label, files = true, still = false }) {
  const gl = canvas.getContext('webgl2', { antialias: false, alpha: false, powerPreference: 'high-performance' });
  if (!gl) return null;
  const hdr = gl.getExtension('EXT_color_buffer_float') || gl.getExtension('EXT_color_buffer_half_float');
  const format = hdr ? gl.RGBA16F : gl.RGBA8;
  const small = matchMedia('(max-width: 760px)').matches;

  const programs = {};
  for (const [name, sources] of Object.entries(PROGRAMS)) {
    const program = gl.createProgram();
    sources.forEach((source, i) => {
      const shader = gl.createShader(i ? gl.FRAGMENT_SHADER : gl.VERTEX_SHADER);
      gl.shaderSource(shader, `#version 300 es\nprecision highp float;${i ? 'out vec4 color;' : ''}\n${source}`);
      gl.compileShader(shader);
      if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS) && !gl.isContextLost()) throw new Error(`${name}: ${gl.getShaderInfoLog(shader)}`);
      gl.attachShader(program, shader);
    });
    gl.linkProgram(program);
    if (!gl.getProgramParameter(program, gl.LINK_STATUS) && !gl.isContextLost()) throw new Error(`${name}: ${gl.getProgramInfoLog(program)}`);
    programs[name] = { program, places: {} };
  }

  let units;
  const use = (name, values) => {
    const { program, places } = programs[name];
    gl.useProgram(program);
    units = 0;
    for (const [key, v] of Object.entries(values)) {
      const place = places[key] ??= gl.getUniformLocation(program, key);
      if (v instanceof WebGLTexture) {
        gl.activeTexture(gl.TEXTURE0 + units);
        gl.bindTexture(gl.TEXTURE_2D, v);
        gl.uniform1i(place, units++);
      } else if (v.length === 16) gl.uniformMatrix4fv(place, false, v);
      else if (v.length) gl[`uniform${v.length}fv`](place, v);
      else gl.uniform1f(place, v);
    }
  };

  const texture = (filter = gl.LINEAR) => {
    const t = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, t);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, filter);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    return t;
  };

  const icons = {};
  for (const [name, path] of Object.entries(ICONS)) {
    const image = new OffscreenCanvas(264, 324), pen = image.getContext('2d');
    pen.strokeStyle = pen.fillStyle = '#fff';
    pen.save();
    pen.translate(72, name === 'check' ? 102 : 56);
    pen.scale(5, 5);
    Object.assign(pen, { lineWidth: name === 'check' ? 2.8 : 1.7, lineCap: 'round', lineJoin: 'round' });
    pen.stroke(new Path2D(path));
    pen.restore();
    if (name !== 'check') {
      for (const [y, width, alpha] of [[212, 150, 0.6], [244, 96, 0.35]]) {
        pen.globalAlpha = alpha;
        pen.beginPath();
        pen.roundRect(57, y, width, 16, 8);
        pen.fill();
      }
    }
    icons[name] = texture(gl.LINEAR_MIPMAP_LINEAR);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, image);
    gl.generateMipmap(gl.TEXTURE_2D);
  }

  // the picture is drawn with smooth edges, then blurred in three sizes for the glow
  const scene = gl.createFramebuffer(), colors = gl.createRenderbuffer(), depth = gl.createRenderbuffer();
  const target = scale => ({ scale, texture: texture(), frame: gl.createFramebuffer(), width: 1, height: 1 });
  const flat = target(1), glows = [2, 4, 8].map(s => [target(s), target(s)]);
  let quality = Math.min(devicePixelRatio || 1, small ? 1.5 : 1.75), width = 0, height = 0;

  function resize() {
    const w = Math.max(2, Math.round(canvas.clientWidth * quality)), h = Math.max(2, Math.round(canvas.clientHeight * quality));
    if (w === width && h === height) return;
    canvas.width = width = w;
    canvas.height = height = h;
    const samples = Math.min(4, gl.getInternalformatParameter(gl.RENDERBUFFER, format, gl.SAMPLES)[0] ?? 0);
    gl.bindFramebuffer(gl.FRAMEBUFFER, scene);
    for (const [buffer, kind, slot] of [[colors, format, gl.COLOR_ATTACHMENT0], [depth, gl.DEPTH_COMPONENT24, gl.DEPTH_ATTACHMENT]]) {
      gl.bindRenderbuffer(gl.RENDERBUFFER, buffer);
      gl.renderbufferStorageMultisample(gl.RENDERBUFFER, samples, kind, w, h);
      gl.framebufferRenderbuffer(gl.FRAMEBUFFER, slot, gl.RENDERBUFFER, buffer);
    }
    for (const t of [flat, ...glows.flat()]) {
      t.width = Math.max(1, Math.round(w / t.scale));
      t.height = Math.max(1, Math.round(h / t.scale));
      gl.bindTexture(gl.TEXTURE_2D, t.texture);
      gl.texImage2D(gl.TEXTURE_2D, 0, format, t.width, t.height, 0, gl.RGBA, hdr ? gl.HALF_FLOAT : gl.UNSIGNED_BYTE, null);
      gl.bindFramebuffer(gl.FRAMEBUFFER, t.frame);
      gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, t.texture, 0);
    }
  }

  const strip = count => gl.drawArraysInstanced(gl.TRIANGLE_STRIP, 0, 4, count);

  function draw(time) {
    resize();
    const aspect = width / height, shot = pose(time, aspect), { eye } = shot, view = camera(shot, aspect);
    const now = time % LOOP;
    const moving = files ? FILES.map(f => ({ ...f, ...state(f, now) })).filter(f => Math.abs(f.x) < 6.5) : [];
    const stopped = moving.find(f => f.stopped >= 0 && f.stopped < HOLD + 0.4);
    const seen = shot.files ?? 1, alert = (stopped?.bad ?? 0) * seen;
    const center = project(view, [0, 0, 0]);

    gl.bindFramebuffer(gl.FRAMEBUFFER, scene);
    gl.viewport(0, 0, width, height);
    gl.depthMask(true);
    gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
    gl.disable(gl.BLEND);
    gl.disable(gl.DEPTH_TEST);
    use('back', { center: center[2] > 0 ? center.slice(0, 2) : [0, 0], aspect, time, alert, flash: shot.flash ?? 0 });
    gl.drawArrays(gl.TRIANGLES, 0, 3);

    gl.enable(gl.DEPTH_TEST);
    for (const [shape, squash, power, turn] of [[[RADIUS, 0.052, 0], 1.25, 1.75, 1], [[RADIUS * 1.13, 0.012, 24], 1, 0.9, -1], [[RADIUS * 1.21, 0.007, 90], 1, 0.6, 1]]) {
      use('ring', { view, shape, squash, eye, time: time * turn, alert, power: power * (1 + alert * 0.35) });
      gl.drawArrays(gl.TRIANGLES, 0, 160 * 12 * 6);
    }

    gl.enable(gl.BLEND);
    gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
    const yaw = shot.yaw ?? 0;
    for (const f of moving.sort((a, b) => a.z - b.z)) {
      const at = [f.x, f.y, f.z];
      const alpha = seen * smooth(shot.hide - 0.8, shot.hide, f.x) * smooth(6.4, 4.4, f.x) * smooth(0.7, 1.9, Math.hypot(...minus(eye, at)));
      if (alpha < 0.01) continue;
      for (let layer = 5; layer >= 0; layer--) {
        use('file', { view, at, size: CARD, yaw, layer, icon: icons[f.icon], tick: icons.check, bad: f.bad, done: f.done, alpha });
        strip(1);
      }
    }

    gl.depthMask(false);
    gl.blendFunc(gl.ONE, gl.ONE);
    use('veil', { view, time, alert, hit: stopped ? Math.exp(-stopped.stopped * 1.3) * seen : 0, where: stopped ? [stopped.y / RADIUS, stopped.z / RADIUS] : [0, 0] });
    strip(1);
    use('dust', { view, eye, time, alert, thick: 0.017 });
    strip(small ? 170 : 420);
    if (stopped && stopped.stopped < 1.5 && seen > 0.5) {
      use('sparks', { view, eye, at: [-0.08, stopped.y, stopped.z], age: stopped.stopped });
      strip(110);
    }

    gl.disable(gl.DEPTH_TEST);
    gl.disable(gl.BLEND);
    gl.bindFramebuffer(gl.READ_FRAMEBUFFER, scene);
    gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, flat.frame);
    gl.blitFramebuffer(0, 0, width, height, 0, 0, width, height, gl.COLOR_BUFFER_BIT, gl.NEAREST);
    let from = flat;
    for (const [a, b] of glows) {
      for (const [source, to, x, y] of [[from, a, 1, 0], [a, b, 0, 1], [b, a, 1.6, 0], [a, b, 0, 1.6]]) {
        gl.bindFramebuffer(gl.FRAMEBUFFER, to.frame);
        gl.viewport(0, 0, to.width, to.height);
        use('blur', { image: source.texture, step1: [x / to.width, y / to.height], cut: source === flat ? 0.24 : 0 });
        gl.drawArrays(gl.TRIANGLES, 0, 3);
      }
      from = b;
    }
    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
    gl.viewport(0, 0, width, height);
    use('final', { image: flat.texture, b1: glows[0][1].texture, b2: glows[1][1].texture, b3: glows[2][1].texture, time: time % 7, fade: shot.fade ?? 0 });
    gl.drawArrays(gl.TRIANGLES, 0, 3);

    if (label) {
      const f = stopped && stopped.stopped < HOLD - 0.1 ? stopped : null;
      const place = f && project(view, [f.x, f.y - CARD[1], f.z]);
      label(f && { x: (place[0] + 1) / 2, y: (1 - place[1]) / 2, text: f.problem, fixed: f.done > 0.5, show: smooth(0.12, 0.35, f.stopped) * smooth(HOLD - 0.1, HOLD - 0.35, f.stopped) });
    }
  }

  // only runs while it can be seen. gives up some sharpness on a slow computer
  let running = false, visible = false, last = 0, time = 0, slow = 0, frames = 0;
  const frame = now => {
    if (!running) return;
    const gone = Math.min(now - last, 100);
    last = now;
    time += gone / 1000;
    if (++frames > 20 && quality > 0.8) {
      slow = slow * 0.95 + gone * 0.05;
      if (slow > 26) { quality = Math.max(0.75, quality * 0.8); slow = 16; frames = 0; }
    }
    draw(time);
    requestAnimationFrame(frame);
  };
  const update = () => {
    const should = visible && !document.hidden && !still;
    if (should && !running) { running = true; last = performance.now(); slow = 16; requestAnimationFrame(frame); }
    if (!should) running = false;
  };
  if (still) time = 4;
  new IntersectionObserver(([entry]) => { visible = entry.isIntersecting; if (visible && still) draw(time); update(); }).observe(canvas);
  new ResizeObserver(() => { if (!running) draw(time); }).observe(canvas);
  document.addEventListener('visibilitychange', update);
  canvas.addEventListener('webglcontextlost', () => { running = false; canvas.dispatchEvent(new CustomEvent('gate-lost')); });
  draw(time);
  return { draw: () => draw(time) };
}
