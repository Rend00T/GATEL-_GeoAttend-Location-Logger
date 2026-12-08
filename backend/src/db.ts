import {PrismaPg} from "@prisma/adapter-pg";
import {PrismaClient, Prisma} from "./generated/client/client.js";

export function connect(url: string) {
  return new PrismaClient({adapter: new PrismaPg({connectionString: url, connectionTimeoutMillis: 5000})});
}
export type Db = ReturnType<typeof connect>;
export type Tx = Prisma.TransactionClient;

export async function lock(db: Tx, namespace: string, key: string | number) {
  await db.$queryRaw`SELECT 1 FROM pg_advisory_xact_lock(hashtext(${namespace}), hashtext(${String(key)}))`;
}
