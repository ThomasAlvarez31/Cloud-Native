FROM node:20-alpine AS build
WORKDIR /app
ARG NG_BUILD_CONFIG=production
ARG BASE_HREF=/
COPY package.json ./
RUN npm install
COPY . .
RUN npm run build -- --configuration=$NG_BUILD_CONFIG --base-href=$BASE_HREF

FROM nginx:alpine
COPY --from=build /app/dist/pedidos360-frontend /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
