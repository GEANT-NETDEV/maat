package org.geant.maat.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.geant.maat.utils.ServiceHttpClient;
import org.geant.maat.utils.ServiceReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DirtiesContext
@TestPropertySource(properties = {"serviceService.type=extended", "serviceService.checkExistingService=true"})
class BackwardRelationshipServiceTest extends HttpTest {

    private static final String CHILD_NAME = "child-service";

    private final ObjectMapper mapper = new ObjectMapper();
    private final ServiceHttpClient client = new ServiceHttpClient();

    @Test
    @DisplayName("When adding new service with set-name-move bref: relation then characteristic should be moved to ref: relation and names set")
    void createWithSetNameMove() {
        var parent = client.sendPostAndParse(serviceUrlNoSlash(), clearService(null).put("name", "parent-service").toString());
        String parentHref = parent.get("href").textValue();
        String category = parent.get("category").textValue();

        var child = client.sendPostAndParse(serviceUrlNoSlash(),
                clearService(brefRelationship(category, parentHref, "set-name-move", "serviceRelationshipCharacteristic")).toString());
        String childHref = child.get("href").textValue();

        JsonNode backward = findRelationship(client.sendGetAndParse(parentHref), childHref);
        assertNotNull(backward);
        assertEquals("ref:" + category, backward.get("relationshipType").textValue());
        assertEquals(CHILD_NAME, backward.get("service").get("name").textValue());
        assertEquals(characteristic(), backward.get("serviceRelationshipCharacteristic"));

        JsonNode forward = findRelationship(client.sendGetAndParse(childHref), parentHref);
        assertEquals(parent.get("name").textValue(), forward.get("service").get("name").textValue());
        assertFalse(forward.has("serviceRelationshipCharacteristic"));
    }

    @Test
    @DisplayName("When serviceRelationship uses resourceRelationshipCharacteristic name then it should be moved as serviceRelationshipCharacteristic")
    void createWithSetNameMoveAndOtherCharacteristicName() {
        var parent = client.sendPostAndParse(serviceUrlNoSlash(), clearService(null).toString());
        String parentHref = parent.get("href").textValue();
        String category = parent.get("category").textValue();

        var child = client.sendPostAndParse(serviceUrlNoSlash(),
                clearService(brefRelationship(category, parentHref, "set-name-move", "resourceRelationshipCharacteristic")).toString());
        String childHref = child.get("href").textValue();

        JsonNode backward = findRelationship(client.sendGetAndParse(parentHref), childHref);
        assertNotNull(backward);
        assertEquals(characteristic(), backward.get("serviceRelationshipCharacteristic"));
        assertFalse(backward.has("resourceRelationshipCharacteristic"));
        assertFalse(findRelationship(client.sendGetAndParse(childHref), parentHref).has("resourceRelationshipCharacteristic"));
    }

    @Test
    @DisplayName("When adding new service with bref: relation with characteristic but without set-name-move then characteristic should stay in child")
    void createWithCharacteristicWithoutSetNameMove() {
        var parent = client.sendPostAndParse(serviceUrlNoSlash(), clearService(null).toString());
        String parentHref = parent.get("href").textValue();
        String category = parent.get("category").textValue();

        var child = client.sendPostAndParse(serviceUrlNoSlash(),
                clearService(brefRelationship(category, parentHref, null, "serviceRelationshipCharacteristic")).toString());
        String childHref = child.get("href").textValue();

        JsonNode backward = findRelationship(client.sendGetAndParse(parentHref), childHref);
        assertNotNull(backward);
        assertFalse(backward.has("serviceRelationshipCharacteristic"));
        assertEquals(characteristic(), findRelationship(client.sendGetAndParse(childHref), parentHref).get("serviceRelationshipCharacteristic"));
    }

    @Test
    @DisplayName("When updating service with new set-name-move bref: relation then characteristic should be moved to ref: relation")
    void updateWithSetNameMove() {
        var parent = client.sendPostAndParse(serviceUrlNoSlash(), clearService(null).toString());
        String parentHref = parent.get("href").textValue();
        String category = parent.get("category").textValue();

        var child = client.sendPostAndParse(serviceUrlNoSlash(), clearService(null).toString());
        String childHref = child.get("href").textValue();

        ObjectNode updateJson = mapper.createObjectNode();
        updateJson.putArray("serviceRelationship").add(brefRelationship(category, parentHref, "set-name-move", "serviceRelationshipCharacteristic"));
        client.sendPatchAndParse(childHref, updateJson.toString());

        JsonNode backward = findRelationship(client.sendGetAndParse(parentHref), childHref);
        assertNotNull(backward);
        assertEquals("ref:" + category, backward.get("relationshipType").textValue());
        assertEquals(characteristic(), backward.get("serviceRelationshipCharacteristic"));
        assertFalse(findRelationship(client.sendGetAndParse(childHref), parentHref).has("serviceRelationshipCharacteristic"));
    }

    @Test
    @DisplayName("When changing relationshipType of existing relation then it should be rejected")
    void updateRelationshipTypeRejected() {
        var parent = client.sendPostAndParse(serviceUrlNoSlash(), clearService(null).toString());
        String parentHref = parent.get("href").textValue();
        String category = parent.get("category").textValue();

        var child = client.sendPostAndParse(serviceUrlNoSlash(),
                clearService(brefRelationship(category, parentHref, null, "serviceRelationshipCharacteristic")).toString());
        String childHref = child.get("href").textValue();

        JsonNode parentBefore = client.sendGetAndParse(parentHref);
        JsonNode childBefore = client.sendGetAndParse(childHref);

        ObjectNode changed = brefRelationship(category, parentHref, null, "serviceRelationshipCharacteristic");
        changed.put("relationshipType", "ref:" + category);
        ObjectNode updateJson = mapper.createObjectNode();
        updateJson.putArray("serviceRelationship").add(changed);
        var response = client.sendPatch(childHref, updateJson.toString());
        assertEquals(400, response.statusCode());

        assertEquals(parentBefore.get("serviceRelationship"), client.sendGetAndParse(parentHref).get("serviceRelationship"));
        assertEquals(childBefore.get("serviceRelationship"), client.sendGetAndParse(childHref).get("serviceRelationship"));
    }

    // relationship == null creates a service without relationships
    private ObjectNode clearService(JsonNode relationship) {
        ObjectNode service = ServiceReader.getDefaultService();
        service.put("name", CHILD_NAME);
        ArrayNode relationships = service.putArray("serviceRelationship");
        if (relationship != null) relationships.add(relationship);
        return service;
    }

    private ArrayNode characteristic() {
        ArrayNode characteristic = mapper.createArrayNode();
        characteristic.addObject().put("name", "policy_index").put("value", "1");
        return characteristic;
    }

    // name == null leaves service.name out of the relationship
    private ObjectNode brefRelationship(String category, String href, String name, String characteristicName) {
        String[] hrefTab = href.split("/service/");
        ObjectNode relationship = mapper.createObjectNode();
        relationship.put("relationshipType", "bref:" + category);
        ObjectNode service = relationship.putObject("service").put("id", hrefTab[1]).put("href", href);
        if (name != null) service.put("name", name);
        relationship.set(characteristicName, characteristic());
        return relationship;
    }

    private JsonNode findRelationship(JsonNode service, String href) {
        for (JsonNode j : service.withArray("serviceRelationship")) {
            if (j.get("service").get("href").textValue().equals(href)) return j;
        }
        return null;
    }
}
