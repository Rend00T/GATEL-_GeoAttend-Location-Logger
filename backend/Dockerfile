FROM node:22-bookworm-slim
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends openssl && rm -rf /var/lib/apt/lists/*
COPY package*.json ./
RUN npm ci
COPY prisma ./prisma
COPY prisma.config.ts tsconfig.json ./
COPY src ./src
RUN npm run build && mkdir -p /data/media && chown -R node:node /data
USER node
EXPOSE 3000
CMD ["sh","-c","npm run migrate && exec npm start"]
