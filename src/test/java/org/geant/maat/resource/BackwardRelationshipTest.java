package org.geant.maat.resource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.geant.maat.utils.RelationshipHelper;
import org.geant.maat.utils.ResourceHttpClient;
import org.geant.maat.utils.ResourceReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import static com.jayway.jsonpath.JsonPath.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
@DirtiesContext
@TestPropertySource(properties = {"resourceService.type=extended", "resourceService.checkExistingResource=true"})
class BackwardRelationshipTest extends HttpTest{

    private final ObjectMapper mapper = new ObjectMapper();
    private final ResourceHttpClient client = new ResourceHttpClient();
    private final String example_resource_clear = ResourceReader.getStringResource("resourceClear.json", "schema.json");
    private final RelationshipHelper relationshipHelper=new RelationshipHelper();
    @Test
    @DisplayName("When adding new resource with bref: relation to existing resource")
    void createWithBrefToClear() throws JsonProcessingException {
        var response1 = client.sendPost(resourceUrlNoSlash(), example_resource_clear);
        assertEquals(HttpStatus.CREATED.value(), response1.statusCode());

        String href1 = parse(response1.body()).read("$.href");
        String id1 = parse(response1.body()).read("$.id");
        String category = parse(response1.body()).read("$.category");

        JsonNode new_resource=relationshipHelper.addRelationshipToResource("bref:", category, href1, example_resource_clear);
        var response2 = client.sendPost(resourceUrlNoSlash(), String.valueOf(new_resource));
        assertEquals(HttpStatus.CREATED.value(), response2.statusCode());

        String href2 = parse(response2.body()).read("$.href");
        JsonNode response2Body=mapper.readTree(response2.body());

        JsonNode backward = findRelationship(client.sendGetAndParse(resourceUrl() + id1), href2);
        assertNotNull(backward);
        assertEquals("ref:" + category, backward.get("relationshipType").textValue());
        assertEquals(new_resource.get("resourceRelationship"), response2Body.get("resourceRelationship"));
    }

    @Test
    @DisplayName("When adding new resource with relation without bref: prefix then it should be rejected")
    void createWithNoneToClear() throws JsonProcessingException {
        var response1 = client.sendPost(resourceUrlNoSlash(), example_resource_clear);
        assertEquals(HttpStatus.CREATED.value(), response1.statusCode());

        String href1 = parse(response1.body()).read("$.href");
        String id1 = parse(response1.body()).read("$.id");

        JsonNode new_resource=relationshipHelper.addRelationshipToResource("", "testRelation", href1, example_resource_clear);
        var response2 = client.sendPost(resourceUrlNoSlash(), String.valueOf(new_resource));
        assertEquals(HttpStatus.BAD_REQUEST.value(), response2.statusCode());

        JsonNode response1Body=mapper.readTree(response1.body());
        var updatedResponse1=client.sendGetAndParse(resourceUrl() + id1);
        assertEquals(response1Body.get("resourceRelationship"), updatedResponse1.get("resourceRelationship"));
    }

    @Test
    @DisplayName("When adding new resource with bref: relation to no existing resource with checking return")
    void createWithBrefToNoExistingCheck(){
        var response = client.sendPost(resourceUrl(), ResourceReader.getStringResource("resourceNoExisting.json", "schema.json"));
        assertEquals(HttpStatus.NOT_FOUND.value(), response.statusCode());
    }

    @Test
    @DisplayName("When changing relationshipType of existing relation then it should be rejected")
    void updateBrefRelation() {
        var response1 = client.sendPost(resourceUrlNoSlash(), example_resource_clear);
        assertEquals(HttpStatus.CREATED.value(), response1.statusCode());

        String href1 = parse(response1.body()).read("$.href");
        String id1 = parse(response1.body()).read("$.id");
        String category = parse(response1.body()).read("$.category");

        JsonNode new_resource = relationshipHelper.addRelationshipToResource("bref:", category, href1, example_resource_clear);
        var response2 = client.sendPost(resourceUrlNoSlash(), String.valueOf(new_resource));
        assertEquals(HttpStatus.CREATED.value(), response2.statusCode());

        String href2 = parse(response2.body()).read("$.href");
        String id2 = parse(response2.body()).read("$.id");

        JsonNode resource1Before = client.sendGetAndParse(resourceUrl()+id1);
        JsonNode resource2Before = client.sendGetAndParse(resourceUrl()+id2);
        assertEquals("ref:" + category, findRelationship(resource1Before, href2).get("relationshipType").textValue());

        String updateJson = relationshipHelper.updateResourceWithRelation("bref:", category, href2, resource1Before.toString());
        var updatedResponse1 = client.sendPatch(resourceUrl()+id1, updateJson);
        assertEquals(HttpStatus.BAD_REQUEST.value(), updatedResponse1.statusCode());

        assertEquals(resource1Before.get("resourceRelationship"), client.sendGetAndParse(resourceUrl()+id1).get("resourceRelationship"));
        assertEquals(resource2Before.get("resourceRelationship"), client.sendGetAndParse(resourceUrl()+id2).get("resourceRelationship"));
    }
    @Test
    @DisplayName("When updating resource with ref:relation")
    void updateRefRelation() {
        var response1 = client.sendPost(resourceUrlNoSlash(), example_resource_clear);
        assertEquals(HttpStatus.CREATED.value(), response1.statusCode());

        String href1 = parse(response1.body()).read("$.href");
        String id1 = parse(response1.body()).read("$.id");
        String category = parse(response1.body()).read("$.category");

        var response2 = client.sendPost(resourceUrlNoSlash(), example_resource_clear);
        assertEquals(HttpStatus.CREATED.value(), response2.statusCode());

        String href2 = parse(response2.body()).read("$.href");
        String id2 = parse(response2.body()).read("$.id");

        String updateJson = relationshipHelper.updateResourceWithRelation("ref:", category, href2, response1.body());
        var updatedResponse1 = client.sendPatchAndParse(resourceUrl()+id1, updateJson);

        assertEquals(relationshipHelper.addRelationshipToResource("ref:", category, href2, response1.body()).get("resourceRelationship"), updatedResponse1.get("resourceRelationship"));
        JsonNode backward = findRelationship(client.sendGetAndParse(resourceUrl()+id2), href1);
        assertNotNull(backward);
        assertEquals("bref:" + category, backward.get("relationshipType").textValue());
    }

    @Test
    @DisplayName("When updating resource with bref: and ref: relations to the same resource then it should be rejected")
    void updateWithTwoRelationsToSameResourceRejected() throws JsonProcessingException {
        var response1 = client.sendPost(resourceUrlNoSlash(), example_resource_clear);
        assertEquals(HttpStatus.CREATED.value(), response1.statusCode());

        String id1 = parse(response1.body()).read("$.id");
        String category = parse(response1.body()).read("$.category");

        var response2 = client.sendPost(resourceUrlNoSlash(), example_resource_clear);
        assertEquals(HttpStatus.CREATED.value(), response2.statusCode());

        String href2 = parse(response2.body()).read("$.href");
        String id2 = parse(response2.body()).read("$.id");

        String updateJson = relationshipHelper.updateResourceWithRelation("ref:", category, href2, response1.body());
        JsonNode new_resource=relationshipHelper.addRelationshipToResource("bref:", category, href2, updateJson);
        var updatedResponse1=client.sendPatch(resourceUrl()+id1, new_resource.toString());
        assertEquals(HttpStatus.BAD_REQUEST.value(), updatedResponse1.statusCode());

        assertEquals(mapper.readTree(response1.body()).get("resourceRelationship"), client.sendGetAndParse(resourceUrl()+id1).get("resourceRelationship"));
        assertEquals(mapper.readTree(response2.body()).get("resourceRelationship"), client.sendGetAndParse(resourceUrl()+id2).get("resourceRelationship"));
    }

    @Test
    @DisplayName("When updating resource with relation without bref:/ref: prefix then it should be rejected")
    void updateOtherRelation() throws JsonProcessingException {
        var response1 = client.sendPost(resourceUrlNoSlash(), example_resource_clear);
        assertEquals(HttpStatus.CREATED.value(), response1.statusCode());

        String id1 = parse(response1.body()).read("$.id");

        var response2 = client.sendPost(resourceUrlNoSlash(), example_resource_clear);
        assertEquals(HttpStatus.CREATED.value(), response2.statusCode());

        String href2 = parse(response2.body()).read("$.href");
        String id2 = parse(response2.body()).read("$.id");

        String updateJson = relationshipHelper.updateResourceWithRelation("", "testRelation", href2, response1.body());
        var updatedResponse1 = client.sendPatch(resourceUrl()+id1, updateJson);
        assertEquals(HttpStatus.BAD_REQUEST.value(), updatedResponse1.statusCode());

        JsonNode response1Body=mapper.readTree(response1.body());
        JsonNode response2Body=mapper.readTree(response2.body());

        assertEquals(response1Body.get("resourceRelationship"), client.sendGetAndParse(resourceUrl()+id1).get("resourceRelationship"));
        assertEquals(response2Body.get("resourceRelationship"), client.sendGetAndParse(resourceUrl()+id2).get("resourceRelationship"));
    }

    //When deleting resource with bref:relation
    @Test
    @DisplayName("When deleting resource with bref:relation")
    void deleteWithBrefRelation() {
        var response1 = client.sendPostAndParse(resourceUrlNoSlash(), example_resource_clear);

        String href1 = response1.get("href").textValue();
        String id1 = response1.get("id").textValue();
        String category = response1.get("category").textValue();

        JsonNode new_resource=relationshipHelper.addRelationshipToResource("bref:", category, href1, example_resource_clear);
        var response2 = client.sendPostAndParse(resourceUrlNoSlash(), String.valueOf(new_resource));

        String href2 = response2.get("href").textValue();
        String id2 = response2.get("id").textValue();

        assertEquals(new_resource.get("resourceRelationship"), response2.get("resourceRelationship"));
        JsonNode backward = findRelationship(client.sendGetAndParse(resourceUrl()+id1), href2);
        assertNotNull(backward);
        assertEquals("ref:" + category, backward.get("relationshipType").textValue());

        var responseDelete=client.sendDelete(resourceUrl()+id2);
        assertEquals(HttpStatus.NO_CONTENT.value(), responseDelete.statusCode());
        assertEquals(response1.get("resourceRelationship"), client.sendGetAndParse(resourceUrl()+id1).get("resourceRelationship"));
    }

    @Test
    @DisplayName("When adding new resource with two bref: relations to the same resource then it should be rejected")
    void createWithTwoRelationsToSameResourceRejected() {
        var response1 = client.sendPostAndParse(resourceUrlNoSlash(), example_resource_clear);

        String href1 = response1.get("href").textValue();
        String id1 = response1.get("id").textValue();
        String category = response1.get("category").textValue();

        JsonNode new_resource=relationshipHelper.addRelationshipToResource("bref:", category, href1, example_resource_clear);
        new_resource=relationshipHelper.addRelationshipToResource("bref:", category, href1, new_resource.toString());
        var response2 = client.sendPost(resourceUrlNoSlash(), new_resource.toString());
        assertEquals(HttpStatus.BAD_REQUEST.value(), response2.statusCode());

        assertEquals(response1.get("resourceRelationship"), client.sendGetAndParse(resourceUrl()+id1).get("resourceRelationship"));
    }

    @Test
    @DisplayName("When adding new resource with set-name-move bref: relation then characteristic should be moved to ref: relation and names set")
    void createWithSetNameMove() {
        var parent = client.sendPostAndParse(resourceUrlNoSlash(), example_resource_clear);
        String parentHref = parent.get("href").textValue();
        String category = parent.get("category").textValue();

        var child = client.sendPostAndParse(resourceUrlNoSlash(),
                childWithRelationship(brefRelationship(category, parentHref, "set-name-move", "2")).toString());
        String childHref = child.get("href").textValue();

        JsonNode backward = findRelationship(client.sendGetAndParse(parentHref), childHref);
        assertNotNull(backward);
        assertEquals("ref:" + category, backward.get("relationshipType").textValue());
        assertEquals(CHILD_NAME, backward.get("resource").get("name").textValue());
        assertEquals(characteristic("2"), backward.get("resourceRelationshipCharacteristic"));

        JsonNode forward = findRelationship(client.sendGetAndParse(childHref), parentHref);
        assertEquals(parent.get("name").textValue(), forward.get("resource").get("name").textValue());
        assertFalse(forward.has("resourceRelationshipCharacteristic"));
    }

    @Test
    @DisplayName("When adding new resource with bref: relation with characteristic but without set-name-move then characteristic should stay in child")
    void createWithCharacteristicWithoutSetNameMove() {
        var parent = client.sendPostAndParse(resourceUrlNoSlash(), example_resource_clear);
        String parentHref = parent.get("href").textValue();
        String category = parent.get("category").textValue();

        var child = client.sendPostAndParse(resourceUrlNoSlash(),
                childWithRelationship(brefRelationship(category, parentHref, null, "2")).toString());
        String childHref = child.get("href").textValue();

        JsonNode backward = findRelationship(client.sendGetAndParse(parentHref), childHref);
        assertNotNull(backward);
        assertFalse(backward.has("resourceRelationshipCharacteristic"));
        assertEquals(characteristic("2"), findRelationship(client.sendGetAndParse(childHref), parentHref).get("resourceRelationshipCharacteristic"));
    }

    @Test
    @DisplayName("When adding new resource with set-name bref: relation with characteristic then names should be set and characteristic should stay in child")
    void createWithSetNameAndCharacteristic() {
        var parent = client.sendPostAndParse(resourceUrlNoSlash(), example_resource_clear);
        String parentHref = parent.get("href").textValue();
        String category = parent.get("category").textValue();

        var child = client.sendPostAndParse(resourceUrlNoSlash(),
                childWithRelationship(brefRelationship(category, parentHref, "set-name", "2")).toString());
        String childHref = child.get("href").textValue();

        JsonNode backward = findRelationship(client.sendGetAndParse(parentHref), childHref);
        assertNotNull(backward);
        assertEquals(CHILD_NAME, backward.get("resource").get("name").textValue());
        assertFalse(backward.has("resourceRelationshipCharacteristic"));

        JsonNode forward = findRelationship(client.sendGetAndParse(childHref), parentHref);
        assertEquals(parent.get("name").textValue(), forward.get("resource").get("name").textValue());
        assertEquals(characteristic("2"), forward.get("resourceRelationshipCharacteristic"));
    }

    @Test
    @DisplayName("When updating resource with new set-name-move bref: relation then characteristic should be moved to ref: relation")
    void updateWithSetNameMove() {
        var parent = client.sendPostAndParse(resourceUrlNoSlash(), example_resource_clear);
        String parentHref = parent.get("href").textValue();
        String category = parent.get("category").textValue();

        var child = client.sendPostAndParse(resourceUrlNoSlash(), childWithRelationship(null).toString());
        String childHref = child.get("href").textValue();

        ObjectNode updateJson = mapper.createObjectNode();
        updateJson.putArray("resourceRelationship").add(brefRelationship(category, parentHref, "set-name-move", "2"));
        client.sendPatchAndParse(childHref, updateJson.toString());

        JsonNode backward = findRelationship(client.sendGetAndParse(parentHref), childHref);
        assertNotNull(backward);
        assertEquals("ref:" + category, backward.get("relationshipType").textValue());
        assertEquals(characteristic("2"), backward.get("resourceRelationshipCharacteristic"));

        JsonNode forward = findRelationship(client.sendGetAndParse(childHref), parentHref);
        assertEquals(parent.get("name").textValue(), forward.get("resource").get("name").textValue());
        assertFalse(forward.has("resourceRelationshipCharacteristic"));
    }

    @Test
    @DisplayName("When updating existing relation with set-name-move then characteristic should be dropped from child and parent should not change")
    void updateExistingRelationWithSetNameMove() {
        var parent = client.sendPostAndParse(resourceUrlNoSlash(), example_resource_clear);
        String parentHref = parent.get("href").textValue();
        String category = parent.get("category").textValue();

        var child = client.sendPostAndParse(resourceUrlNoSlash(),
                childWithRelationship(brefRelationship(category, parentHref, "set-name-move", "2")).toString());
        String childHref = child.get("href").textValue();

        ObjectNode updateJson = mapper.createObjectNode();
        updateJson.putArray("resourceRelationship").add(brefRelationship(category, parentHref, "set-name-move", "3"));
        client.sendPatchAndParse(childHref, updateJson.toString());

        JsonNode forward = findRelationship(client.sendGetAndParse(childHref), parentHref);
        assertEquals(parent.get("name").textValue(), forward.get("resource").get("name").textValue());
        assertFalse(forward.has("resourceRelationshipCharacteristic"));
        assertEquals(characteristic("2"), findRelationship(client.sendGetAndParse(parentHref), childHref).get("resourceRelationshipCharacteristic"));
    }

    @Test
    @DisplayName("When updating characteristic of ref: relation in parent then it should be saved and child should not change")
    void updateCharacteristicInParent() {
        var parent = client.sendPostAndParse(resourceUrlNoSlash(), example_resource_clear);
        String parentHref = parent.get("href").textValue();
        String category = parent.get("category").textValue();

        var child = client.sendPostAndParse(resourceUrlNoSlash(),
                childWithRelationship(brefRelationship(category, parentHref, "set-name-move", "2")).toString());
        String childHref = child.get("href").textValue();
        JsonNode childBefore = client.sendGetAndParse(childHref).get("resourceRelationship");

        ObjectNode backward = (ObjectNode) findRelationship(client.sendGetAndParse(parentHref), childHref);
        backward.set("resourceRelationshipCharacteristic", characteristic("3"));
        ObjectNode updateJson = mapper.createObjectNode();
        updateJson.putArray("resourceRelationship").add(backward);
        client.sendPatchAndParse(parentHref, updateJson.toString());

        assertEquals(characteristic("3"), findRelationship(client.sendGetAndParse(parentHref), childHref).get("resourceRelationshipCharacteristic"));
        assertEquals(childBefore, client.sendGetAndParse(childHref).get("resourceRelationship"));
    }

    private static final String CHILD_NAME = "cable-segment-2";

    // relationship == null creates a child without relationships
    private ObjectNode childWithRelationship(JsonNode relationship) {
        ObjectNode resource = ResourceReader.getResource("resourceClear.json", "schema.json");
        resource.put("name", CHILD_NAME);
        ArrayNode relationships = resource.putArray("resourceRelationship");
        if (relationship != null) relationships.add(relationship);
        return resource;
    }

    private ArrayNode characteristic(String segmentIndex) {
        ArrayNode characteristic = mapper.createArrayNode();
        characteristic.addObject().put("name", "segment_index").put("value", segmentIndex);
        return characteristic;
    }

    // name == null leaves resource.name out of the relationship
    private ObjectNode brefRelationship(String category, String href, String name, String segmentIndex) {
        ObjectNode relationship = (ObjectNode) relationshipHelper.createRelationshipTypeJson("bref:", category, href);
        if (name != null) ((ObjectNode) relationship.get("resource")).put("name", name);
        relationship.set("resourceRelationshipCharacteristic", characteristic(segmentIndex));
        return relationship;
    }

    private JsonNode findRelationship(JsonNode resource, String href) {
        for (JsonNode j : resource.withArray("resourceRelationship")) {
            if (j.get("resource").get("href").textValue().equals(href)) return j;
        }
        return null;
    }
}
