FROM node:22-bookworm-slim
WORKDIR /app
COPY server.mjs .
ENV PORT=8787 DB_PATH=/data/community.sqlite
EXPOSE 8787
CMD ["node","server.mjs"]
