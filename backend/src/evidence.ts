import {randomUUID} from "node:crypto";
import {mkdir, open, readdir, stat, unlink} from "node:fs/promises";
import {join} from "node:path";
import sharp from "sharp";
import {z} from "zod";
import {digest, reject} from "./http.js";
import {type Db, lock} from "./db.js";

export const photoLimit=4*1024*1024;
export const source=z.enum(["REAL","DEMO"]);
export const timestamp=z.number().int().positive().max(8640000000000000);
export const coords=z.object({latitude:z.number().min(-90).max(90),longitude:z.number().min(-180).max(180)});
export const fix=coords.extend({accuracy:z.number().gt(0).max(30),time:timestamp,mock:z.boolean()});
const sensor=z.object({
  type:z.enum(["ACCELEROMETER","GYROSCOPE","LIGHT","PROXIMITY"]),
  state:z.enum(["AVAILABLE","UNAVAILABLE","WAITING","PAUSED","REGISTRATION_FAILED","STALE"]),
  x:z.number().nullable(),y:z.number().nullable(),z:z.number().nullable(),scalar:z.number().nullable(),
  recordedAt:timestamp,source,accuracy:z.number().int()
}).superRefine((value,ctx)=>{
  const vector=value.type==="ACCELEROMETER" || value.type==="GYROSCOPE";
  const axes=[value.x,value.y,value.z];
  const valid=value.state==="AVAILABLE"
    ? value.scalar!==null && value.scalar>=0 && axes.every(n=>vector?n!==null:n===null)
    : value.scalar===null && axes.every(n=>n===null);
  if (!valid) ctx.addIssue({code:"custom",message:"Invalid sensor measurement"});
});
export const submission=z.object({
  operationId:z.uuid(),sessionId:z.number().int().positive().optional(),locationId:z.number().int().positive(),
  attemptId:z.uuid(),captureId:z.uuid(),sha256:z.string().regex(/^[0-9a-f]{64}$/),
  capturedAt:timestamp,requestedAt:timestamp,inferenceAt:timestamp,faceCount:z.literal(1),
  gpsSource:source,cameraSource:source,faceSource:source,gps:fix,sensors:z.array(sensor).max(4)
});
export type Submission=z.infer<typeof submission>;

export function distance(a: z.infer<typeof coords>,b: z.infer<typeof coords>) {
  const radians=Math.PI/180;
  const x=Math.sin((b.latitude-a.latitude)*radians/2)**2
    +Math.cos(a.latitude*radians)*Math.cos(b.latitude*radians)*Math.sin((b.longitude-a.longitude)*radians/2)**2;
  return 12742000*Math.asin(Math.sqrt(Math.min(1,x)));
}

export function validate(input: Submission, site: z.infer<typeof coords> & {radius:number}, allowSimulation:boolean, now=Date.now()) {
  if (!allowSimulation && [input.gpsSource,input.cameraSource,input.faceSource,...input.sensors.map(s=>s.source)].includes("DEMO"))
    reject(422,"SIMULATION_DISABLED","Bukti simulasi tidak diterima.");
  const {gps}=input;
  if ((gps.mock && input.gpsSource==="REAL") || gps.time<now-30000 || gps.time>now+5000)
    reject(422,"GPS_INVALID","Lokasi sudah kedaluwarsa atau tidak memenuhi kebijakan.");
  const meters=distance(gps,site);
  if (meters+gps.accuracy>site.radius) reject(422,"OUTSIDE_GEOFENCE","Lokasi belum berada di dalam area presensi.");
  if (input.requestedAt>input.capturedAt || input.capturedAt>input.inferenceAt || input.inferenceAt>now+5000
      || input.requestedAt<now-120000) reject(422,"CAPTURE_EXPIRED","Ambil ulang foto presensi.");
  const seen=new Set<string>();
  for (const item of input.sensors) {
    const vector=item.type==="ACCELEROMETER" || item.type==="GYROSCOPE";
    if (seen.has(item.type) || item.recordedAt>input.capturedAt+1000 ||
        item.recordedAt<now-120000 || (vector && item.recordedAt<input.requestedAt-2000))
      reject(422,"SENSOR_INVALID","Snapshot sensor tidak sesuai waktu pengambilan foto.");
    seen.add(item.type);
  }
  return meters;
}

export async function jpeg(file: Express.Multer.File | undefined, expected?:string) {
  if (!file || !file.size || file.size>photoLimit || file.mimetype!=="image/jpeg")
    return reject(422,"INVALID_PHOTO","Unggah foto JPEG yang valid.");
  const hash=digest(file.buffer);
  if (expected && hash!==expected) reject(422,"PHOTO_DIGEST","Isi foto berbeda dari bukti pengambilan.");
  try {
    const decoder=sharp(file.buffer,{limitInputPixels:12000000,failOn:"warning"});
    const metadata=await decoder.metadata();
    if (metadata.format!=="jpeg" || metadata.exif) throw new Error("JPEG is not normalized");
    await decoder.resize({width:64,height:64,fit:"inside"}).toBuffer();
  } catch {
    return reject(422,"INVALID_PHOTO","Foto JPEG tidak dapat dibaca atau belum dinormalisasi.");
  }
  return {bytes:file.buffer,digest:hash,size:file.size};
}

export async function publish(directory:string, image:Awaited<ReturnType<typeof jpeg>>) {
  const id=randomUUID();
  await mkdir(directory,{recursive:true});
  const path=join(directory,id+".jpg");
  const output=await open(path,"wx",0o600);
  try {
    await output.writeFile(image.bytes);
    await output.sync();
  } finally { await output.close(); }
  return {id,digest:image.digest,size:image.size};
}

export async function sweep(db:Db,directory:string,now=Date.now()) {
  await mkdir(directory,{recursive:true});
  for (const file of await readdir(directory,{withFileTypes:true})) {
    if (!file.isFile() || !/^[0-9a-f-]{36}\.jpg$/.test(file.name)) continue;
    const path=join(directory,file.name);
    const info=await stat(path).catch(()=>null);
    if (!info || now-info.mtimeMs<=86400000) continue;
    await db.$transaction(async tx=>{
      await lock(tx,"media-sweep",1);
      const id=file.name.slice(0,-4);
      const saved=await tx.media.findUnique({where:{id},include:{evidence:true,activity:true,profile:true}});
      if (saved?.evidence || saved?.activity || saved?.profile) return;
      if (saved) await tx.media.delete({where:{id}});
      await unlink(path).catch((error:NodeJS.ErrnoException)=>{if(error.code!=="ENOENT") throw error;});
    });
  }
}
