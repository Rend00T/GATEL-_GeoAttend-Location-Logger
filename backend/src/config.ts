import "dotenv/config";
import {resolve} from "node:path";
import {z} from "zod";

export function config(env: NodeJS.ProcessEnv = process.env) {
  const values = z.object({
    NODE_ENV: z.enum(["development", "test", "production"]).default("development"),
    DATABASE_URL: z.url({protocol: /^postgres(?:ql)?$/}),
    JWT_SECRET: z.string().min(32).refine(value => !value.startsWith("replace-")),
    HOST: z.string().default("127.0.0.1"),
    PORT: z.coerce.number().int().min(1).max(65535).default(3000),
    MEDIA_DIR: z.string().default("./media"),
    ALLOW_SIMULATION: z.enum(["true","false"]).default("false")
  }).parse(env);
  if (values.NODE_ENV === "production" && values.ALLOW_SIMULATION === "true") {
    throw new Error("Simulation is disabled in production.");
  }
  return {...values, MEDIA_DIR: resolve(values.MEDIA_DIR)};
}
export type Config = ReturnType<typeof config>;
