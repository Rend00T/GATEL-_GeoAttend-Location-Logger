import {createHash} from "node:crypto";
import {z} from "zod";

export class Failure extends Error {
  constructor(readonly status: number, readonly code: string, message: string) {super(message);}
}
export const reject = (status: number, code: string, message: string): never => {throw new Failure(status,code,message);};
export const id = z.coerce.number().int().positive().max(2147483647);
export const digest = (data: string | Buffer) => createHash("sha256").update(data).digest("hex");
export const missing = () => reject(404,"NOT_FOUND","Data tidak ditemukan.");
export const forbidden = () => reject(403,"FORBIDDEN","Akses ditolak.");
export const unauthorized = () => reject(401,"UNAUTHORIZED","Sesi tidak berlaku. Silakan masuk.");
export function epoch(value: Date | null | undefined) {return value?.getTime() ?? 0;}
export const pagination = z.object({limit: z.coerce.number().int().min(1).max(100).default(50),
  offset: z.coerce.number().int().min(0).max(100000).default(0)});
