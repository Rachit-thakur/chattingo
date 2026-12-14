# Chattingo -- Docker Deployment Guide

A beginner-friendly guide to run **Chattingo** locally using Docker
containers.

Chattingo is a real-time chat application built with: - **Frontend:**
React - **Backend:** Spring Boot (Java) - **Database:** MySQL - **Web
server / reverse proxy:** Nginx - **Containerization:** Docker

This guide uses separate `docker run` commands so you can understand how
each container works. Docker Compose can be added as a next step.

------------------------------------------------------------------------

## 1. What will we run?

We will run three containers:

  -------------------------------------------------------------------------
  Container              Purpose                             Container port
  ---------------------- --------------------- ----------------------------
  `chattingo-frontend`   Serves the React                                80
                         website using Nginx   

  `chattingo-backend`    Runs the Spring Boot                          8080
                         API and WebSocket     
                         service               

  `chattingo-mysql`      Stores users, chats                           3306
                         and messages          
  -------------------------------------------------------------------------

The containers communicate over a Docker network named
`chattingo-network`.

### Application request flow

``` text
Your browser
    |
    | http://localhost
    v
Frontend container (Nginx :80)
    |
    | /api, /auth and /ws requests
    v
Backend container (Spring Boot :8080)
    |
    v
MySQL container (:3306)
```

Only the frontend port is published to the host computer. Nginx forwards
backend requests over the private Docker network.

 **Screenshot 1 -- Final application architecture**
```
                  USER
                   |
                   |
             Web Browser
                   |
             HTTP :80
                   |
                   v
       +-----------------------+
       |  FRONTEND CONTAINER  |
       |                       |
       |  React Application    |
       |  Nginx Web Server     |
       +-----------------------+
                   |
          Docker Network
       (chattingo-network)
                   |
                   v
       +-----------------------+
       |  BACKEND CONTAINER   |
       |                       |
       |  Spring Boot          |
       |  Java 17              |
       |  REST APIs             |
       |  WebSocket             |
       |  JWT Authentication   |
       +-----------------------+
                   |
          Docker Network
       (chattingo-network)
                   |
                   v
       +-----------------------+
       |   MYSQL CONTAINER    |
       |                       |
       |   MySQL 8.0           |
       |   chattingo_db        |
       +-----------------------+
                   |
                   v
       +-----------------------+
       |    DOCKER VOLUME     |
       |                       |
       |    chattingo-data    |
       |    Persistent Data   |
       +-----------------------+ -->
 ```

------------------------------------------------------------------------

## 2. Requirements

Install these before starting:

1.  **Git** -- to download the project.
2.  **Docker** -- to build and run containers.
3.  **A terminal** -- commands in this guide are written for
    Linux/Ubuntu.
4.  **A web browser** -- to open the application.

Check that Git and Docker are installed:

``` bash
git --version
docker --version
```

Check Docker Compose is not required for this manual deployment.

Make sure Docker is running:

``` bash
sudo systemctl status docker
```

If Docker commands require `sudo` on your machine, add `sudo` before the
Docker commands in this guide.

------------------------------------------------------------------------

## 3. Download the project

Clone the repository:

``` bash
git clone <YOUR_GITHUB_REPOSITORY_URL>
```

Move into the project directory. Replace `chattingo` if your cloned
folder has a different name:

``` bash
cd chattingo
```

The project should have this basic structure:

``` text
chattingo/
├── backend/
│   ├── Dockerfile
│   ├── .dockerignore
│   ├── pom.xml
│   └── src/
├── frontend/
│   ├── Dockerfile
│   ├── .dockerignore
│   ├── nginx.conf
│   ├── package.json
│   ├── package-lock.json
│   └── src/
└── README.md
```

> **Screenshot -- Project files in the editor or terminal**

  ![project structure](images/Screenshot74.png)

------------------------------------------------------------------------

## 4. Check the Dockerfiles and Nginx configuration

This repository should contain:

-   `backend/Dockerfile` -- builds the Spring Boot JAR and runs it using
    a Java runtime image.
-   `frontend/Dockerfile` -- builds the React application using Node.js,
    then serves the build output using Nginx.
-   `frontend/nginx.conf` -- serves the React website and forwards API,
    authentication and WebSocket requests to the backend.

The Nginx configuration must route these paths to the backend:

-   `/api/`
-   `/auth/`
-   `/ws`

For this setup, the frontend API configuration should use the browser's
current origin as its default API base URL. This lets the browser call
the same host that serves the website.

> **-- Backend Dockerfile**

```bash
# ==========================================
# Stage 1: Build the Spring Boot Application
# ==========================================

# Use Maven with Java 17 to build the application
FROM maven:3.9-eclipse-temurin-17 AS build

# Set the working directory inside the container
WORKDIR /app

# Copy Maven configuration and wrapper files
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./

# Download all Maven dependencies in advance
# This improves build efficiency through Docker layer caching
RUN mvn dependency:go-offline

# Copy the application source code
COPY src/ src/

# Compile the source code and package it into an executable JAR
# Tests are skipped to speed up the Docker image build
RUN mvn clean package -DskipTests


# ==========================================
# Stage 2: Run the Spring Boot Application
# ==========================================

# Use a lightweight Java 17 JRE image for running the application
# Maven and build tools are not required at runtime
FROM eclipse-temurin:17-jre

# Set the working directory inside the runtime container
WORKDIR /app

# Copy the executable JAR from the build stage
COPY --from=build /app/target/chattingo-0.0.1-SNAPSHOT.jar app.jar

# Document that the Spring Boot application listens on port 8080
EXPOSE 8080

# Start the Spring Boot application when the container launches
ENTRYPOINT ["java", "-jar", "app.jar"] -->
```
> **-- Frontend Dockerfile**

```bash
# ==========================================
# Stage 1: Build the React Application
# ==========================================

# Use Node.js 22 slim image to build the React application
FROM node:22-slim AS build

# Set the working directory inside the container
WORKDIR /app

# Copy package.json and package-lock.json
# These files contain project dependencies and their versions
COPY package*.json ./

# Install dependencies using npm ci
# Ensures a clean and reproducible installation based on package-lock.json
RUN npm ci

# Copy the remaining React application source code
COPY . .

# Build the React application for production
# Generates optimized static files in the build directory
RUN npm run build


# ==========================================
# Stage 2: Serve the React Application
# ==========================================

# Use lightweight Nginx Alpine image to serve static files
FROM nginx:stable-alpine AS production

# Copy the production build files from the build stage
# Nginx serves these files as the frontend application
COPY --from=build /app/build/ /usr/share/nginx/html/

# Copy custom Nginx configuration
# This config controls how Nginx serves the React application
COPY nginx.conf /etc/nginx/nginx.conf

# Expose port 80 for HTTP traffic
EXPOSE 80
```
> **-- Nginx configuration**
```bash

# ==========================================
# Nginx Global Events Configuration
# ==========================================

events {
    # Defines the connection handling configuration
}


# ==========================================
# HTTP Server Configuration
# ==========================================

http {

    # Load MIME types to identify file formats correctly
    # For example: HTML, CSS, JavaScript, JSON, images, etc.
    include /etc/nginx/mime.types;

    server {

        # Listen for incoming HTTP requests on port 80
        listen 80;


        # ==========================================
        # Backend API Reverse Proxy
        # ==========================================

        # Forward all API requests to the Spring Boot backend
        location /api/ {
            proxy_pass http://backend:8080;
        }


        # ==========================================
        # Authentication Reverse Proxy
        # ==========================================

        # Forward authentication requests to the backend
        location /auth/ {
            proxy_pass http://backend:8080;
        }


        # ==========================================
        # WebSocket Reverse Proxy
        # ==========================================

        # Forward WebSocket connections to the backend
        location /ws {
            proxy_pass http://backend:8080;

            # Enable HTTP/1.1 for WebSocket communication
            proxy_http_version 1.1;

            # Forward WebSocket upgrade headers
            proxy_set_header Upgrade $http_upgrade;
            proxy_set_header Connection "upgrade";
        }


        # ==========================================
        # React Frontend Configuration
        # ==========================================

        # Serve React production build files using Nginx
        location / {
            root /usr/share/nginx/html;

            # Serve the requested file if it exists.
            # Otherwise, redirect the request internally to index.html.
            # This supports React client-side routing.
            try_files $uri $uri/ /index.html;
        }
    }
}

```

------------------------------------------------------------------------

## 5. Create a Docker network

Docker containers on the same user-defined network can communicate with
each other using container names or network aliases.

Create the network:

``` bash
docker network create chattingo-network
```

Check that it exists:

``` bash
docker network ls
```

> **Screenshot 6 -- Docker network created**
>
> ```{=html}
> <!-- Add terminal screenshot here. -->
> ```

------------------------------------------------------------------------

## 6. Start the MySQL container

Create a named Docker volume so database files remain stored even if the
MySQL container is removed:

``` bash
docker volume create chattingo-data
```

Start MySQL:

``` bash
docker run -d \
  --name chattingo-mysql \
  --network chattingo-network \
  -e MYSQL_DATABASE=chattingo_db \
  -e MYSQL_USER=admin \
  -e MYSQL_PASSWORD='CHANGE_ME_DB_PASSWORD' \
  -e MYSQL_ROOT_PASSWORD='CHANGE_ME_ROOT_PASSWORD' \
  -v chattingo-data:/var/lib/mysql \
  mysql:8.0
```

**Important:** Replace both example passwords with your own strong
passwords. Keep a record of the application database password because
the backend must use the same value.

Wait until MySQL is ready. Check its logs:

``` bash
docker logs -f chattingo-mysql
```

Look for a message indicating that MySQL is ready for connections. Press
`Ctrl+C` to stop following the logs; this does not stop the container.

You can also check the container status:

``` bash
docker ps
```

> **Screenshot 7 -- MySQL container running and ready**
>
> ```{=html}
> <!-- Add terminal screenshot here. -->
> ```

------------------------------------------------------------------------

## 7. Build the backend image

Open a terminal in the repository root and build the backend image:

``` bash
docker build -t chattingo-backend:v1 ./backend
```

This command uses `backend/` as the build context and creates an image
named `chattingo-backend` with the tag `v1`.

Check that the image exists:

``` bash
docker images
```

> **Screenshot 8 -- Backend Docker image built**
>
> ```{=html}
> <!-- Add terminal screenshot here. -->
> ```

------------------------------------------------------------------------

## 8. Start the backend container

Generate a JWT secret. The application uses this secret to sign and
validate authentication tokens:

``` bash
JWT_SECRET=$(openssl rand -base64 32)
```

Now start the backend:

``` bash
docker run -d \
  --name chattingo-backend \
  --network chattingo-network \
  --network-alias backend \
  -e SPRING_DATASOURCE_URL='jdbc:mysql://chattingo-mysql:3306/chattingo_db' \
  -e SPRING_DATASOURCE_USERNAME='admin' \
  -e SPRING_DATASOURCE_PASSWORD='CHANGE_ME_DB_PASSWORD' \
  -e JWT_SECRET="$JWT_SECRET" \
  chattingo-backend:v1
```

Replace `CHANGE_ME_DB_PASSWORD` with the same database password you used
when starting MySQL.

Why are these settings needed?

-   `--network chattingo-network` connects the backend to the same
    network as MySQL.
-   `--network-alias backend` gives the backend a network hostname of
    `backend`. Nginx uses this hostname to reach it.
-   `SPRING_DATASOURCE_URL` tells Spring Boot to connect to MySQL using
    the MySQL container's name, not `localhost`.
-   `JWT_SECRET` provides the secret used by the application's JWT
    authentication.

Check the backend logs:

``` bash
docker logs -f chattingo-backend
```

Wait for Spring Boot to finish starting. Press `Ctrl+C` to stop
following the logs.

> **Screenshot 9 -- Backend started successfully**
>
> ```{=html}
> <!-- Add terminal screenshot here. -->
> ```

------------------------------------------------------------------------

## 9. Build the frontend image

Build the frontend image from the repository root:

``` bash
docker build -t chattingo-frontend:v1 ./frontend
```

The frontend Dockerfile builds the React application in a Node.js build
stage. The final image uses Nginx to serve the generated static files.

Check the image:

``` bash
docker images
```

> **Screenshot 10 -- Frontend Docker image built**
>
> ```{=html}
> <!-- Add terminal screenshot here. -->
> ```

------------------------------------------------------------------------

## 10. Start the frontend container

Start the frontend and publish its port:

``` bash
docker run -d \
  --name chattingo-frontend \
  --network chattingo-network \
  -p 80:80 \
  chattingo-frontend:v1
```

What does `-p 80:80` mean?

-   First `80`: port on your computer (host).
-   Second `80`: port inside the frontend container.

Nginx serves the website and forwards `/api/`, `/auth/` and `/ws`
traffic to `http://backend:8080` over the Docker network.

> **Screenshot 11 -- Frontend container running**
>
> ```{=html}
> <!-- Add terminal screenshot here. -->
> ```

------------------------------------------------------------------------

## 11. Verify all containers

Run:

``` bash
docker ps
```

You should see these three containers in the running state:

-   `chattingo-mysql`
-   `chattingo-backend`
-   `chattingo-frontend`

The frontend should show a port mapping similar to `0.0.0.0:80->80/tcp`.
The backend and MySQL ports do not need to be published to the host for
this setup.

> **Screenshot 12 -- All three containers running**
>
> ```{=html}
> <!-- Add terminal screenshot here. -->
> ```

------------------------------------------------------------------------

## 12. Open Chattingo

On the same computer where the containers are running, open:

``` text
http://localhost
```

Create an account and sign in.

> **Screenshot 13 -- Chattingo home or login page**
>
> ```{=html}
> <!-- Add browser screenshot here. -->
> ```
> **Screenshot 14 -- Successful login**
>
> ```{=html}
> <!-- Add browser screenshot here. -->
> ```

------------------------------------------------------------------------

## 13. Test messaging from another device on the same Wi-Fi

You can test the application from another phone or laptop connected to
the same Wi-Fi network.

On the computer running Docker, find its local IP address:

``` bash
hostname -I
```

Use the local network IPv4 address, usually something like
`192.168.x.x`. Do not use the `172.x.x.x` addresses that belong to
Docker networks.

On the other device, open:

``` text
http://YOUR_COMPUTER_LAN_IP
```

For example:

``` text
http://192.168.1.10
```

Create a second account on that device. Sign in to the first account on
your computer and the second account on the other device. Start a
one-to-one chat and send a test message in both directions.

**Important:** - Both devices must be connected to the same
Wi-Fi/network. - The computer running Docker must remain switched on. -
The frontend container must be running. - This local IP address is not a
public internet address. People outside your network cannot use it to
access the app.

> **Screenshot 15 -- Chattingo open on a second device**
>
> ```{=html}
> <!-- Add mobile/second-device screenshot here. -->
> ```
> **Screenshot 16 -- Message exchanged between two accounts**
>
> ```{=html}
> <!-- Add screenshots showing both sides of the conversation here. -->
> ```

------------------------------------------------------------------------

## 14. Useful Docker commands

Check running containers:

``` bash
docker ps
```

View logs:

``` bash
docker logs chattingo-mysql
docker logs chattingo-backend
docker logs chattingo-frontend
```

Follow logs continuously:

``` bash
docker logs -f chattingo-backend
```

Stop the application containers:

``` bash
docker stop chattingo-frontend chattingo-backend chattingo-mysql
```

Start them again:

``` bash
docker start chattingo-mysql chattingo-backend chattingo-frontend
```

Remove the containers (only when you intentionally want to recreate
them):

``` bash
docker rm -f chattingo-frontend chattingo-backend chattingo-mysql
```

**Database warning:** The `chattingo-data` volume stores MySQL data.
Removing a container does not remove this named volume. Do not remove
the volume if you want to keep your database.

To see volumes:

``` bash
docker volume ls
```

------------------------------------------------------------------------

## 15. Troubleshooting

### Website does not open

Check whether the frontend container is running:

``` bash
docker ps
docker logs chattingo-frontend
```

Make sure port 80 is not already being used by another service on your
computer.

### Backend cannot connect to MySQL

Check the MySQL container:

``` bash
docker logs chattingo-mysql
```

Confirm that: - MySQL is ready. - Both containers are connected to
`chattingo-network`. - The backend JDBC hostname is `chattingo-mysql`,
not `localhost`. - Database name, username and password match.

### Login or signup request fails

Check the backend logs:

``` bash
docker logs chattingo-backend
```

Check the frontend Nginx configuration and confirm that `/auth/` is
forwarded to `http://backend:8080`.

Also confirm that `/api/` and `/ws` are forwarded to the backend.

### One device can open the app but another cannot

Confirm that both devices are on the same Wi-Fi network. Check the
computer's current LAN IP again with:

``` bash
hostname -I
```

If the computer has a firewall enabled, it may need to allow incoming
connections on TCP port 80 from your local network.

------------------------------------------------------------------------

## 16. Security notes

This guide is for learning and local-network testing, not a production
deployment.

-   Replace the example database passwords with strong, unique
    passwords.
-   Use a newly generated JWT secret. Do not commit it to GitHub.
-   Do not commit `.env` files, passwords, tokens or other secrets.
-   Do not expose MySQL port 3306 or backend port 8080 publicly.
-   For public internet access, use a properly secured cloud/VPS
    deployment, HTTPS, firewall rules and production-grade secrets
    management.

------------------------------------------------------------------------

## 17. Current limitations and next step

This guide runs the three containers manually using `docker run`. Each
container is managed with a separate command.

A useful next improvement is **Docker Compose**. It lets you describe
the frontend, backend, database, network, volume and environment
configuration in one YAML file and manage the application as a group.

------------------------------------------------------------------------

## Screenshots checklist

Add screenshots to a `screenshots/` folder in the repository and replace
the screenshot placeholders above.

Suggested screenshots:

1.  Application architecture
2.  Project folder structure
3.  Backend Dockerfile
4.  Frontend Dockerfile
5.  Nginx configuration
6.  Docker network
7.  MySQL ready
8.  Backend image
9.  Backend started
10. Frontend image
11. Frontend started
12. All containers running
13. Application page
14. Successful login
15. Application on a second device
16. Message exchange between two accounts