package org.geant.maat.resource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.geant.maat.utils.ResourceHttpClient;
import org.geant.maat.utils.ResourceReader;
import org.geant.maat.utils.ServiceReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DirtiesContext
@TestPropertySource(properties = {
        "resourceService.type=extended", "resourceService.checkExistingResource=true",
        "serviceService.type=extended", "serviceService.checkExistingService=true"})
class MixedBackwardRelationshipTest extends HttpTest {

    private static final String RESOURCE_NAME = "child-resource";
    private static final String SERVICE_NAME = "child-service";

    private final ObjectMapper mapper = new ObjectMapper();
    private final ResourceHttpClient client = new ResourceHttpClient();

    @Test
    @DisplayName("When adding new resource with set-name-move bref: relation to service then characteristic should be moved to service as resourceRelationshipCharacteristic")
    void resourceToServiceWithSetNameMove() {
        var service = client.sendPostAndParse(serviceUrlNoSlash(), service(null).toString());
        String serviceHref = service.get("href").textValue();

        ObjectNode resourceJson = resource(null);
        resourceJson.putArray("serviceRelationship").add(
                relationship("service", "bref:" + service.get("category").textValue(), serviceHref, "set-name-move", "serviceRelationshipCharacteristic"));
        var resource = client.sendPostAndParse(resourceUrlNoSlash(), resourceJson.toString());
        String resourceHref = resource.get("href").textValue();

        JsonNode backward = findRelationship(client.sendGetAndParse(serviceHref), "resourceRelationship", "resource", resourceHref);
        assertNotNull(backward);
        assertEquals("ref:" + resource.get("category").textValue(), backward.get("relationshipType").textValue());
        assertEquals(RESOURCE_NAME, backward.get("resource").get("name").textValue());
        assertEquals(characteristic(), backward.get("resourceRelationshipCharacteristic"));
        assertFalse(backward.has("serviceRelationshipCharacteristic"));

        JsonNode forward = findRelationship(client.sendGetAndParse(resourceHref), "serviceRelationship", "service", serviceHref);
        assertNotNull(forward);
        assertEquals(SERVICE_NAME, forward.get("service").get("name").textValue());
        assertFalse(forward.has("serviceRelationshipCharacteristic"));
    }

    @Test
    @DisplayName("When adding new service with set-name-move bref: relation to resource then characteristic should be moved to resource as serviceRelationshipCharacteristic")
    void serviceToResourceWithSetNameMove() {
        var resource = client.sendPostAndParse(resourceUrlNoSlash(), resource(null).toString());
        String resourceHref = resource.get("href").textValue();

        ObjectNode serviceJson = service(null);
        serviceJson.putArray("resourceRelationship").add(
                relationship("resource", "bref:" + resource.get("category").textValue(), resourceHref, "set-name-move", "resourceRelationshipCharacteristic"));
        var service = client.sendPostAndParse(serviceUrlNoSlash(), serviceJson.toString());
        String serviceHref = service.get("href").textValue();

        JsonNode backward = findRelationship(client.sendGetAndParse(resourceHref), "serviceRelationship", "service", serviceHref);
        assertNotNull(backward);
        assertEquals("ref:" + service.get("category").textValue(), backward.get("relationshipType").textValue());
        assertEquals(SERVICE_NAME, backward.get("service").get("name").textValue());
        assertEquals(characteristic(), backward.get("serviceRelationshipCharacteristic"));
        assertFalse(backward.has("resourceRelationshipCharacteristic"));

        JsonNode forward = findRelationship(client.sendGetAndParse(serviceHref), "resourceRelationship", "resource", resourceHref);
        assertNotNull(forward);
        assertEquals(RESOURCE_NAME, forward.get("resource").get("name").textValue());
        assertFalse(forward.has("resourceRelationshipCharacteristic"));
    }

    @Test
    @DisplayName("When adding new resource with bref: relation to service without set-name-move then characteristic should stay in resource")
    void resourceToServiceWithoutSetNameMove() {
        var service = client.sendPostAndParse(serviceUrlNoSlash(), service(null).toString());
        String serviceHref = service.get("href").textValue();

        ObjectNode resourceJson = resource(null);
        resourceJson.putArray("serviceRelationship").add(
                relationship("service", "bref:" + service.get("category").textValue(), serviceHref, null, "serviceRelationshipCharacteristic"));
        var resource = client.sendPostAndParse(resourceUrlNoSlash(), resourceJson.toString());
        String resourceHref = resource.get("href").textValue();

        JsonNode backward = findRelationship(client.sendGetAndParse(serviceHref), "resourceRelationship", "resource", resourceHref);
        assertNotNull(backward);
        assertFalse(backward.has("resourceRelationshipCharacteristic"));
        assertFalse(backward.has("serviceRelationshipCharacteristic"));

        JsonNode forward = findRelationship(client.sendGetAndParse(resourceHref), "serviceRelationship", "service", serviceHref);
        assertEquals(characteristic(), forward.get("serviceRelationshipCharacteristic"));
    }

    private String serviceUrlNoSlash() {
        return String.format("http://localhost:%s/serviceInventoryManagement/v4.0.0/service", randomServerPort);
    }

    // relationship == null creates a resource without relationships
    private ObjectNode resource(JsonNode relationship) {
        ObjectNode resource = ResourceReader.getResource("resourceClear.json", "schema.json");
        resource.put("name", RESOURCE_NAME);
        ArrayNode relationships = resource.putArray("resourceRelationship");
        if (relationship != null) relationships.add(relationship);
        return resource;
    }

    // relationship == null creates a service without relationships
    private ObjectNode service(JsonNode relationship) {
        ObjectNode service = ServiceReader.getDefaultService();
        service.put("name", SERVICE_NAME);
        ArrayNode relationships = service.putArray("serviceRelationship");
        if (relationship != null) relationships.add(relationship);
        return service;
    }

    private ArrayNode characteristic() {
        ArrayNode characteristic = mapper.createArrayNode();
        characteristic.addObject().put("name", "segment_index").put("value", "2");
        return characteristic;
    }

    // targetName is "resource" or "service"; name == null leaves the target name out of the relationship
    private ObjectNode relationship(String targetName, String relationshipType, String href, String name, String characteristicName) {
        ObjectNode relationship = mapper.createObjectNode();
        relationship.put("relationshipType", relationshipType);
        ObjectNode target = relationship.putObject(targetName)
                .put("id", href.substring(href.lastIndexOf('/') + 1))
                .put("href", href);
        if (name != null) target.put("name", name);
        relationship.set(characteristicName, characteristic());
        return relationship;
    }

    private JsonNode findRelationship(JsonNode entity, String relationshipsName, String targetName, String href) {
        for (JsonNode j : entity.path(relationshipsName)) {
            if (j.get(targetName).get("href").textValue().equals(href)) return j;
        }
        return null;
    }
}
