// 쉼이 v3 — SDF raymarcher with studio lighting, matte clay + knit scarf + jelly comma
#include <math.h>
#include <stdio.h>
#include <stdlib.h>

typedef struct { float x, y, z; } v3;
static inline v3 V(float x, float y, float z) { v3 r = {x, y, z}; return r; }
static inline v3 add(v3 a, v3 b) { return V(a.x + b.x, a.y + b.y, a.z + b.z); }
static inline v3 sub(v3 a, v3 b) { return V(a.x - b.x, a.y - b.y, a.z - b.z); }
static inline v3 mul(v3 a, float s) { return V(a.x * s, a.y * s, a.z * s); }
static inline v3 mulv(v3 a, v3 b) { return V(a.x * b.x, a.y * b.y, a.z * b.z); }
static inline float dot(v3 a, v3 b) { return a.x * b.x + a.y * b.y + a.z * b.z; }
static inline float len(v3 a) { return sqrtf(dot(a, a)); }
static inline v3 norm(v3 a) { return mul(a, 1.0f / len(a)); }
static inline v3 cross(v3 a, v3 b) { return V(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x); }
static inline float clampf(float x, float a, float b) { return x < a ? a : (x > b ? b : x); }
static inline v3 mixv(v3 a, v3 b, float t) { return add(a, mul(sub(b, a), t)); }
static inline float sstep(float a, float b, float x) { float t = clampf((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); }
static inline float signf(float x) { return x < 0 ? -1.0f : 1.0f; }

static float smin(float a, float b, float k) { float h = fmaxf(k - fabsf(a - b), 0) / k; return fminf(a, b) - h * h * k * 0.25f; }
static float smax(float a, float b, float k) { return -smin(-a, -b, k); }
static float sdEll(v3 p, v3 r) {
  float k0 = len(V(p.x / r.x, p.y / r.y, p.z / r.z));
  float k1 = len(V(p.x / (r.x * r.x), p.y / (r.y * r.y), p.z / (r.z * r.z)));
  return k0 * (k0 - 1.0f) / k1;
}
static float sdRC(v3 p, v3 a, v3 b, float r1, float r2) {
  v3 ba = sub(b, a); float l2 = dot(ba, ba); float rr = r1 - r2; float a2 = l2 - rr * rr; float il2 = 1.0f / l2;
  v3 pa = sub(p, a); float y = dot(pa, ba); float z = y - l2;
  v3 xv = sub(mul(pa, l2), mul(ba, y)); float x2 = dot(xv, xv); float y2 = y * y * l2; float z2 = z * z * l2;
  float k = signf(rr) * rr * rr * x2;
  if (signf(z) * a2 * z2 > k) return sqrtf(x2 + z2) * il2 - r2;
  if (signf(y) * a2 * y2 < k) return sqrtf(x2 + y2) * il2 - r1;
  return (sqrtf(x2 * a2 * il2) + y * rr) * il2 - r1;
}
static v3 rotX(v3 p, float a) { float c = cosf(a), s = sinf(a); return V(p.x, c * p.y - s * p.z, s * p.y + c * p.z); }
static v3 rotY(v3 p, float a) { float c = cosf(a), s = sinf(a); return V(c * p.x + s * p.z, p.y, -s * p.x + c * p.z); }
static v3 rotZ(v3 p, float a) { float c = cosf(a), s = sinf(a); return V(c * p.x - s * p.y, s * p.x + c * p.y, p.z); }

// hash noise for micro texture
static float hash3(int x, int y, int z) { unsigned h = (unsigned)(x * 374761393 + y * 668265263 + z * 2147483647u); h = (h ^ (h >> 13)) * 1274126177u; return ((h ^ (h >> 16)) & 0xffff) / 65535.0f; }
static float vnoise(v3 p) {
  int ix = (int)floorf(p.x), iy = (int)floorf(p.y), iz = (int)floorf(p.z);
  float fx = p.x - ix, fy = p.y - iy, fz = p.z - iz;
  fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy); fz = fz * fz * (3 - 2 * fz);
  float a = hash3(ix, iy, iz), b = hash3(ix + 1, iy, iz), c = hash3(ix, iy + 1, iz), d = hash3(ix + 1, iy + 1, iz);
  float e = hash3(ix, iy, iz + 1), f = hash3(ix + 1, iy, iz + 1), g = hash3(ix, iy + 1, iz + 1), h = hash3(ix + 1, iy + 1, iz + 1);
  float x1 = a + (b - a) * fx, x2 = c + (d - c) * fx, x3 = e + (f - e) * fx, x4 = g + (h - g) * fx;
  float y1 = x1 + (x2 - x1) * fy, y2 = x3 + (x4 - x3) * fy;
  return y1 + (y2 - y1) * fz;
}


static int g_shape=0; static float g_yaw=0; 
#define FLOOR (-50.0f)
static float sdRCyl(v3 p,float r,float h,float rd){float dx=sqrtf(p.x*p.x+p.z*p.z)-r+rd,dy=fabsf(p.y)-h+rd;return fminf(fmaxf(dx,dy),0)+sqrtf(fmaxf(dx,0)*fmaxf(dx,0)+fmaxf(dy,0)*fmaxf(dy,0))-rd;}
static float sdRBox(v3 p,v3 b,float r){float x=fabsf(p.x)-b.x+r,y=fabsf(p.y)-b.y+r,z=fabsf(p.z)-b.z+r;float o=sqrtf(fmaxf(x,0)*fmaxf(x,0)+fmaxf(y,0)*fmaxf(y,0)+fmaxf(z,0)*fmaxf(z,0));return fminf(fmaxf(x,fmaxf(y,z)),0)+o-r;}
static float tor(v3 p,float R,float r){float q=sqrtf(p.x*p.x+p.z*p.z)-R;return sqrtf(q*q+p.y*p.y)-r;}
static float map(v3 p,int*mat){
  p=rotY(p,g_yaw); int m=1; float d=1e9f;
  if(g_shape==0){ // crown
    float R=0.50f; 
    float ang=atan2f(p.x,p.z); float seg=6.2831853f/5.0f; float k=roundf(ang/seg); float la=ang-k*seg;
    float rad=sqrtf(p.x*p.x+p.z*p.z);
    float flare=R+0.10f*(p.y+0.3f);
    float tri=1.0f-fabsf(la)/(seg*0.5f); // 1 at tip
    float top=-0.06f+0.50f*powf(clampf(tri,0,1),1.25f);
    float wall=fabsf(rad-flare)-0.045f;
    float h=smax(p.y-top,-(p.y+0.36f),0.05f);
    d=smax(wall,h*0.62f,0.07f)*0.72f;
    d=smin(d,tor(V(p.x,p.y+0.34f,p.z),R-0.0f,0.085f),0.05f); m=5;
    float ca=k*seg; v3 tip=V(sinf(ca)*(R+0.085f),0.47f,cosf(ca)*(R+0.085f));
    float ball=len(sub(p,tip))-0.095f; if(ball<d){d=smin(d,ball,0.03f);m=5;}
    v3 gem=V(sinf(ca)*(R+0.02f),-0.10f,cosf(ca)*(R+0.02f)); float g=len(sub(p,gem))-0.085f; if(g<d){d=g;m=3;}
  } else if(g_shape==1){ // cloud
    float s_[8][4]={{-0.70f,-0.08f,0.05f,0.22f},{-0.40f,0.06f,0.02f,0.30f},{-0.05f,0.02f,-0.08f,0.33f},{0.33f,0.10f,0.0f,0.31f},{0.68f,-0.05f,0.05f,0.24f},{-0.22f,-0.08f,0.26f,0.25f},{0.18f,-0.09f,0.28f,0.25f},{0.52f,-0.12f,0.22f,0.20f}};
    for(int i=0;i<8;i++)d=smin(d,len(sub(p,V(s_[i][0],s_[i][1],s_[i][2])))-s_[i][3],0.07f);
    d=smax(d,-(p.y+0.25f),0.16f); d*=0.85f;
  } else if(g_shape==2){ // podium block
    d=sdRBox(sub(p,V(0,-1.95f,0)),V(0.80f,2.5f,0.50f),0.13f);
  } else if(g_shape==3){ // gift
    d=sdRBox(sub(p,V(0,-0.16f,0)),V(0.46f,0.36f,0.46f),0.07f); m=1;
    float lid=sdRBox(sub(p,V(0,0.20f,0)),V(0.52f,0.12f,0.52f),0.06f); if(lid<d){d=lid;}
    v3 qb=sub(p,V(0,-0.16f,0)),ql=sub(p,V(0,0.20f,0));
    float rb=fminf(fminf(sdRBox(qb,V(0.09f,0.355f,0.475f),0.03f),sdRBox(qb,V(0.475f,0.355f,0.09f),0.03f)),fminf(sdRBox(ql,V(0.09f,0.135f,0.535f),0.03f),sdRBox(ql,V(0.535f,0.135f,0.09f),0.03f)));
    if(rb<d){d=rb;m=6;}
    v3 q1=rotZ(sub(p,V(0.17f,0.46f,0.0f)),-0.5f),q2=rotZ(sub(p,V(-0.17f,0.46f,0.0f)),0.5f);
    float t1=sqrtf(powf(sqrtf(q1.x*q1.x/1.7f+q1.y*q1.y)-0.10f,2)+q1.z*q1.z*0.5f)-0.045f;
    float t2=sqrtf(powf(sqrtf(q2.x*q2.x/1.7f+q2.y*q2.y)-0.10f,2)+q2.z*q2.z*0.5f)-0.045f;
    float bow=smin(fminf(t1,t2),len(sub(p,V(0,0.40f,0)))-0.085f,0.04f)*0.8f; if(bow<d){d=bow;m=6;}
  }
  *mat=m; return d;
}
static float mapd(v3 p) { int m; return map(p, &m); }

static v3 calcNormal(v3 p) {
  const float h = 0.0005f;
  v3 k1 = V(1, -1, -1), k2 = V(-1, -1, 1), k3 = V(-1, 1, -1), k4 = V(1, 1, 1);
  return norm(add(add(mul(k1, mapd(add(p, mul(k1, h)))), mul(k2, mapd(add(p, mul(k2, h))))),
                  add(mul(k3, mapd(add(p, mul(k3, h)))), mul(k4, mapd(add(p, mul(k4, h)))))));
}
static float softShadow(v3 ro, v3 rd, float k) {
  float res = 1.0f, t = 0.012f, ph = 1e10f;
  for (int i = 0; i < 64 && t < 3.0f; i++) {
    float h = mapd(add(ro, mul(rd, t)));
    float y = h * h / (2.0f * ph); float dd = sqrtf(fmaxf(h * h - y * y, 0));
    res = fminf(res, k * dd / fmaxf(0.0f, t - y));
    ph = h; t += clampf(h, 0.008f, 0.15f);
    if (res < 0.001f) break;
  }
  res = clampf(res, 0, 1);
  return res * res * (3 - 2 * res);
}
static float calcAO(v3 p, v3 n) {
  float occ = 0, sca = 1;
  for (int i = 0; i < 7; i++) {
    float h = 0.008f + 0.045f * i;
    float d = mapd(add(p, mul(n, h)));
    occ += (h - d) * sca; sca *= 0.8f;
  }
  return clampf(1.0f - 1.9f * occ, 0, 1);
}
static float thickness(v3 p, v3 n) {  // for translucency
  float t = 0;
  for (int i = 1; i <= 5; i++) { float h = 0.03f * i; t += fmaxf(0.0f, -mapd(sub(p, mul(n, h)))) / h; }
  return clampf(t / 5.0f, 0, 1);
}

// 2D decal helpers (front-projected object space)
static float arcD(float x, float y, float cx, float cy, float r, int upper) {
  float dx = x - cx, dy = y - cy;
  float d = fabsf(sqrtf(dx * dx + dy * dy) - r);
  float lim = r * 0.2f;
  if (upper ? (dy < lim) : (dy > -lim)) {
    float ex = sqrtf(r * r - lim * lim), ey = upper ? lim : -lim;
    d = fminf(sqrtf((dx - ex) * (dx - ex) + (dy - ey) * (dy - ey)), sqrtf((dx + ex) * (dx + ex) + (dy - ey) * (dy - ey)));
  }
  return d;
}
static float segD(float x, float y, float ax, float ay, float bx, float by) {
  float px = x - ax, py = y - ay, vx = bx - ax, vy = by - ay;
  float h = clampf((px * vx + py * vy) / (vx * vx + vy * vy), 0, 1);
  float dx = px - vx * h, dy = py - vy * h; return sqrtf(dx * dx + dy * dy);
}
static v3 lin(float r, float g, float b) { return V(powf(r, 2.2f), powf(g, 2.2f), powf(b, 2.2f)); }

static v3 shade(v3 pos, v3 n, v3 rd, int mat) {
  v3 op = rotY(pos, g_yaw);
  v3 base; float specAmt = 0.035f, specPow = 14.0f, sheen = 0.06f, sssAmt = 0.0f;
  v3 sssCol = V(1, 1, 1);

  if(mat==1){base=lin(0.965f,0.965f,0.955f);sssAmt=0.22f;sssCol=V(1,0.95f,0.93f);
    if(g_shape==3)base=lin(0.42f,0.86f,0.98f);}
  else if(mat==5){base=lin(1.0f,0.71f,0.16f);specAmt=0.35f;specPow=38;sheen=0.22f;sssAmt=0.45f;sssCol=V(1,0.75f,0.4f);}
  else if(mat==6){base=lin(1.0f,0.97f,0.90f);specAmt=0.08f;}
  else {base=lin(0.36f,0.86f,0.99f);specAmt=0.6f;specPow=90;sheen=0.25f;sssAmt=0.7f;sssCol=V(0.55f,0.95f,1);}
  v3 V_ = mul(rd, -1);
  float ndv = clampf(dot(n, V_), 0, 1);
  float ao = calcAO(pos, n);
  // studio rig
  v3 Lk = norm(V(-0.55f, 0.72f, 0.62f)); v3 Ck = V(1.00f, 0.975f, 0.95f);
  v3 Lf = norm(V(0.75f, 0.25f, 0.55f));  v3 Cf = V(0.82f, 0.92f, 1.00f);
  v3 Lr = norm(V(0.35f, 0.55f, -0.8f));  v3 Cr = V(0.90f, 0.97f, 1.00f);
  float sh = softShadow(add(pos, mul(n, 0.003f)), Lk, 7.0f);
  float dk = clampf((dot(n, Lk) + 0.25f) / 1.25f, 0, 1);
  float df = clampf((dot(n, Lf) + 0.3f) / 1.3f, 0, 1);
  float dr = clampf(dot(n, Lr), 0, 1);
  float sky = 0.55f + 0.45f * n.y;
  float bnc = clampf(-n.y, 0, 1);
  v3 lighting = V(0, 0, 0);
  lighting = add(lighting, mul(Ck, 1.35f * dk * (0.25f + 0.75f * sh)));
  lighting = add(lighting, mul(Cf, 0.38f * df * ao));
  lighting = add(lighting, mul(V(0.78f, 0.92f, 1.0f), 0.62f * sky * ao));
  lighting = add(lighting, mul(V(1.0f, 1.0f, 1.0f), 0.30f * bnc * ao));
  lighting = add(lighting, mul(Cr, 0.35f * dr * ao));
  v3 col = mulv(base, lighting);
  // translucency (light through thin parts + wrap)
  if (sssAmt > 0) {
    float th = thickness(pos, n);
    float back = clampf(dot(rd, mul(Lk, -1)) * 0.5f + 0.5f, 0, 1);
    float tr = (1.0f - th) * (0.35f + 0.65f * back);
    float wrapT = sstep(-0.35f, 0.1f, dot(n, Lk)) * (1.0f - sstep(0.1f, 0.55f, dot(n, Lk)));
    col = add(col, mulv(mulv(base, sssCol), mul(V(1, 1, 1), sssAmt * (0.35f * tr + 0.25f * wrapT) * ao)));
  }
  // specular (blinn) + fresnel sheen
  v3 H = norm(add(Lk, V_));
  float spec = powf(clampf(dot(n, H), 0, 1), specPow) * specAmt * sh;
  v3 H2 = norm(add(Lf, V_));
  spec += powf(clampf(dot(n, H2), 0, 1), specPow) * specAmt * 0.3f;
  float fres = powf(1.0f - ndv, 4.0f);
  col = add(col, V(spec, spec, spec));
  col = add(col, mul(V(0.85f, 0.95f, 1.0f), sheen * fres * ao));
  if (mat == 4) {  // eye catchlights
    float c1 = powf(clampf(dot(n, norm(add(norm(V(-0.4f, 0.8f, 0.5f)), V_))), 0, 1), 300.0f) * 3.0f;
    col = add(col, V(c1, c1, c1));
  }
  return col;
}

static float tm(float x) {  // filmic-ish
  x *= 0.78f;
  float a = 2.51f, b = 0.03f, c = 2.43f, d = 0.59f, e = 0.14f;
  return clampf((x * (a * x + b)) / (x * (c * x + d) + e), 0, 1);
}

int main(int argc,char**argv){const char*out=argv[1];g_shape=atoi(argv[2]);g_yaw=atof(argv[3])*3.14159265f/180;float cy=atof(argv[4]);float zoom=atof(argv[5]);float ty=atof(argv[6]);
  int W=atoi(argv[7]),H=W,SS=3;
  unsigned char *img = malloc((size_t)W * H * 4);
  v3 ro = V(0, cy, g_shape==2?12.0f:4.6f), ta = V(0, ty, 0);
  v3 ww = norm(sub(ta, ro)), uu = norm(cross(ww, V(0, 1, 0))), vv = cross(uu, ww);
  float fl = zoom;
  v3 Lk = norm(V(-0.55f, 0.72f, 0.62f));
  #pragma omp parallel for schedule(dynamic, 2)
  for (int y = 0; y < H; y++) {
    for (int x = 0; x < W; x++) {
      float ar = 0, ag = 0, ab = 0, aa = 0;
      for (int sy = 0; sy < SS; sy++) for (int sx = 0; sx < SS; sx++) {
        float px = (2.0f * (x + (sx + 0.5f) / SS) - W) / H;
        float py = -(2.0f * (y + (sy + 0.5f) / SS) - H) / H;
        v3 rd = norm(add(add(mul(uu, px), mul(vv, py)), mul(ww, fl)));
        float t = g_shape==2?9.5f:2.5f; int mat = 0, hit = 0;
        for (int i = 0; i < 220; i++) {
          float d = map(add(ro, mul(rd, t)), &mat);
          if (d < 0.00025f * t) { hit = 1; break; }
          t += d * 0.85f;
          if (t > (g_shape==2?15.0f:8.0f)) break;
        }
        float tf = rd.y < 0 ? (FLOOR - ro.y) / rd.y : 1e9f;
        if (hit && t < tf) {
          v3 pos = add(ro, mul(rd, t));
          v3 c = shade(pos, calcNormal(pos), rd, mat);
          ar += tm(c.x); ag += tm(c.y); ab += tm(c.z); aa += 1;
        } else if (tf < 1e8f) {
          v3 pos = add(ro, mul(rd, tf));
          float sh = softShadow(pos, Lk, 4.0f);
          float dd = mapd(pos);
          float occ = 1.0f - sstep(0.0f, 0.22f, dd);
          float r = sqrtf(pos.x * pos.x + (pos.z - 0.05f) * (pos.z - 0.05f));
          float fade = 1.0f - sstep(0.35f, 1.1f, r);
          float a = clampf((0.22f * (1.0f - sh) + 0.55f * occ * occ * occ) * fade, 0, 0.75f);
          ar += a * 0.10f; ag += a * 0.27f; ab += a * 0.36f; aa += a;
        }
      }
      float n = (float)(SS * SS); ar /= n; ag /= n; ab /= n; aa /= n;
      unsigned char *o = img + ((size_t)y * W + x) * 4;
      if (aa > 0.0005f) {
        o[0] = (unsigned char)(clampf(powf(ar / aa, 1 / 2.2f), 0, 1) * 255 + 0.5f);
        o[1] = (unsigned char)(clampf(powf(ag / aa, 1 / 2.2f), 0, 1) * 255 + 0.5f);
        o[2] = (unsigned char)(clampf(powf(ab / aa, 1 / 2.2f), 0, 1) * 255 + 0.5f);
        o[3] = (unsigned char)(clampf(aa, 0, 1) * 255 + 0.5f);
      } else o[0] = o[1] = o[2] = o[3] = 0;
    }
  }
  FILE *f = fopen(out, "wb"); fwrite(img, 1, (size_t)W * H * 4, f); fclose(f);
  return 0;
}
