import {randomBytes, randomUUID} from "node:crypto";
import argon2 from "argon2";
import jwt from "jsonwebtoken";
import {Router, type Request} from "express";
import {rateLimit} from "express-rate-limit";
import {z} from "zod";
import {type Db, type Tx, lock} from "./db.js";
import {type Config} from "./config.js";
import {digest, reject, unauthorized} from "./http.js";
import multer from "multer";
import {jpeg, photoLimit, publish} from "./evidence.js";

export const credentials = z.object({
  identifier: z.string().trim().toLowerCase().regex(/^[a-z0-9._-]{3,64}$/),
  password: z.string().min(1).max(256)
});
export const profile = z.object({name:z.string().trim().min(2).max(100),email:z.email().max(254)});
export const registration = credentials.extend({password:z.string().min(12).max(256)}).extend(profile.shape);
export const hashPassword = (password: string) => argon2.hash(password,{type:argon2.argon2id});
const publicFields = {id:true,identifier:true,name:true,email:true,role:true,active:true,profileMediaId:true} as const;
export type Actor = {id:number; identifier:string; name:string; email:string; role:"ADMIN"|"WORKER"; active:boolean; profileMediaId:string|null; family:string};
const present = <T extends {role:string;profileMediaId:string|null}>({profileMediaId,...user}: T) =>
  ({...user,role:user.role.toLowerCase(),photo:profileMediaId??""});
const refreshInput = z.object({refreshToken:z.string().length(64)});
const claims = z.object({sub:z.string().regex(/^\d+$/),sid:z.uuid()});

export function authentication(db: Db, cfg: Config) {
  async function actor(req: Request): Promise<Actor> {
    const header=req.get("authorization");
    if (!header?.startsWith("Bearer ")) return unauthorized();
    let result;
    try {
      result=claims.parse(jwt.verify(header.slice(7),cfg.JWT_SECRET,
        {algorithms:["HS256"],issuer:"gatel",audience:"gatel-android"}));
    } catch { return unauthorized(); }
    const session=await db.refreshSession.findFirst({
      where:{family:result.sid,userId:Number(result.sub),revokedAt:null,retiredAt:null,expiresAt:{gt:new Date()}},
      include:{user:{select:publicFields}}
    });
    if (!session?.user.active) return unauthorized();
    return {...session.user,family:session.family};
  }

  async function issue(tx: Tx, userId: number, family: string) {
    const refreshToken=randomBytes(32).toString("hex");
    await tx.refreshSession.create({data:{userId,family,digest:digest(refreshToken),
      expiresAt:new Date(Date.now()+30*86400000)}});
    return {accessToken:jwt.sign({sid:family},cfg.JWT_SECRET,
      {algorithm:"HS256",subject:String(userId),issuer:"gatel",audience:"gatel-android",expiresIn:"10m"}),
      refreshToken,expiresIn:600};
  }

  const routes=Router();
  const limited=rateLimit({windowMs:15*60000,limit:40,standardHeaders:"draft-8",legacyHeaders:false,
    handler:(_req,res)=>{res.status(429).json({error:{code:"RATE_LIMIT",message:"Terlalu banyak percobaan. Coba lagi nanti."}});}});
  routes.post("/auth/register",limited,async (req,res)=>{
    const {password,...data}=registration.parse(req.body);
    const user=await db.user.create({data:{...data,passwordHash:await hashPassword(password)},select:publicFields});
    res.status(201).json(present(user));
  });
  routes.post("/auth/login",limited,async (req,res)=>{
    const input=credentials.parse(req.body);
    const user=await db.user.findUnique({where:{identifier:input.identifier}});
    if (!user?.active || !await argon2.verify(user.passwordHash,input.password)) return unauthorized();
    const tokens=await issue(db,user.id,randomUUID());
    const data=await db.user.findUniqueOrThrow({where:{id:user.id},select:publicFields});
    res.json({...tokens,user:present(data)});
  });
  routes.post("/auth/refresh",limited,async (req,res)=>{
    const {refreshToken}=refreshInput.parse(req.body);
    const key=digest(refreshToken);
    const initial=await db.refreshSession.findUnique({where:{digest:key}});
    if (!initial) return unauthorized();
    const result=await db.$transaction(async tx=>{
      await lock(tx,"refresh",initial.family);
      const current=await tx.refreshSession.findUniqueOrThrow({where:{digest:key},include:{user:true}});
      if (current.retiredAt) {
        await tx.refreshSession.updateMany({where:{family:current.family,revokedAt:null},data:{revokedAt:new Date()}});
        return null;
      }
      if (current.revokedAt || current.expiresAt<=new Date() || !current.user.active) return null;
      await tx.refreshSession.update({where:{id:current.id},data:{retiredAt:new Date()}});
      return issue(tx,current.userId,current.family);
    });
    if (!result) return unauthorized();
    res.json(result);
  });
  routes.post("/auth/logout",async (req,res)=>{
    const user=await actor(req);
    await db.$transaction(async tx=>{
      await lock(tx,"refresh",user.family);
      await tx.refreshSession.updateMany({where:{family:user.family,revokedAt:null},data:{revokedAt:new Date()}});
    });
    res.sendStatus(204);
  });
  routes.get(["/auth/me","/users/me"],async (req,res)=>{
    const {family:_,...user}=await actor(req);
    res.json(present(user));
  });
  const upload=multer({limits:{fileSize:photoLimit,files:1,fields:1,fieldSize:16000}});
  routes.patch("/users/me",async (req,res,next)=>{res.locals.identity=await actor(req);next();},
    upload.single("photo"),async (req,res)=>{
      const user=res.locals.identity as Actor;
      const change=profile.parse(req.is("multipart/form-data")?JSON.parse(req.body.metadata):req.body);
      const image=req.file?await jpeg(req.file):null;
      const updated=await db.$transaction(async tx=>{
        const photo=image?await tx.media.create({data:await publish(cfg.MEDIA_DIR,image)}):null;
        return tx.user.update({where:{id:user.id},data:{...change,profileMediaId:photo?.id},select:publicFields});
      });
      res.json(present(updated));
    });
  return {actor,routes};
}
