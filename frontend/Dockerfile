FROM node:22-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:1.28-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY proxy-headers.conf /etc/nginx/shop-proxy-headers.conf
COPY --from=build /src/dist/ /usr/share/nginx/html/
EXPOSE 80

