# 백엔드 Docker 이미지 (Render 무료: 메모리 512MB)
# 빌드:  docker build -t study-ai-backend ./backend
# 실행:  docker run -p 8080:8080 --env-file <환경변수 파일> study-ai-backend

# ── 1단계: 빌드 (JDK + Gradle로 jar 만들기) ──
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# 의존성 목록이 바뀌지 않으면 아래 다운로드 단계는 Docker 캐시를 재사용한다 (소스만 바뀐 빌드가 빨라짐)
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon -q > /dev/null

COPY src ./src
# 테스트는 로컬 Postgres가 필요하므로 이미지 빌드에서는 건너뛴다 (테스트는 로컬/CI에서)
RUN ./gradlew bootJar --no-daemon -x test

# ── 2단계: 실행 (JRE만, 소스·Gradle 없이 jar 하나) → 이미지가 작아진다 ──
FROM eclipse-temurin:21-jre
WORKDIR /app

# root가 아닌 일반 사용자로 실행 (보안 기본)
RUN useradd --system --uid 1001 app
COPY --from=build /app/build/libs/*.jar app.jar
USER app

ENV SPRING_PROFILES_ACTIVE=prod

# 메모리 512MB 컨테이너용 JVM 옵션 (Render 환경변수 JAVA_TOOL_OPTIONS로 덮어쓸 수 있다)
# 실측(9.5MB·1250쪽 PDF 업로드 3회, --memory=512m): 기본값에 가까운 설정은 최대 557MB로 OOM Kill → 아래 설정은 최대 435MB
#  MaxRAMPercentage=35     힙 = 컨테이너 메모리의 35% (512MB → 약 180MB). 나머지는 메타스페이스·스레드·코드 캐시 몫
#  MaxMetaspaceSize=150m   클래스 정보 영역 상한 (실측 약 93MB. Spring AI·Hibernate가 클래스가 많다)
#  ReservedCodeCacheSize   JIT 컴파일 코드 영역 (기본 240MB → 48MB, 실측 약 18MB)
#  Xss512k                 스레드 하나당 스택 (기본 1MB → 절반)
#  UseSerialGC             GC 스레드 1개. CPU·메모리가 작은 서버에서 가장 가벼운 GC
#  TieredStopAtLevel=1     가벼운 JIT만 사용 → 시작이 빠르고 메모리를 덜 씀 (최고 성능은 조금 손해)
#  ExitOnOutOfMemoryError  힙이 부족하면 바로 종료 → Render가 자동으로 다시 띄운다 (반쯤 죽은 상태 방지)
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=35 -XX:MaxMetaspaceSize=150m -XX:ReservedCodeCacheSize=48m -Xss512k -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError"
# glibc가 스레드마다 만드는 메모리 풀(arena) 수 제한. JVM 바깥에서 새는 수십 MB를 줄인다
ENV MALLOC_ARENA_MAX=2

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
