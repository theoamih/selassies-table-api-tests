# Packs Java, Maven and the tests together, so they run the same way on any computer.
# The API is not in here: the tests call it from outside, at the address given in api.url.
FROM maven:3.9.16-eclipse-temurin-21

WORKDIR /suite

# Download the libraries first. Docker keeps this step until pom.xml changes.
COPY pom.xml .
RUN mvn --batch-mode dependency:go-offline

# Then add the tests and the report settings, which change more often.
COPY allurerc.yml .
COPY src ./src

# "docker run <image>" runs the tests. Another Maven goal can be given instead,
# for example "docker run <image> allure:report".
ENTRYPOINT ["mvn", "--batch-mode"]
CMD ["test"]
