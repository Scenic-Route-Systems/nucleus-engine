/*
 * Copyright (c) 2026 Scenic Route Systems LLC. All rights reserved.
 */

package com.impactupgrade.nucleus.client;

import com.azure.identity.ClientSecretCredential;
import com.azure.identity.ClientSecretCredentialBuilder;
import com.impactupgrade.nucleus.environment.Environment;
import com.microsoft.graph.models.DriveItem;
import com.microsoft.graph.models.DriveItemCollectionResponse;
import com.microsoft.graph.models.Site;
import com.microsoft.graph.serviceclient.GraphServiceClient;
import com.microsoft.kiota.ApiException;

import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class MSGraphClient {

    private static final String DEFAULT_SCOPE = "https://graph.microsoft.com/.default";
    private static final String GRAPH_BASE_URL = "https://graph.microsoft.com/v1.0";

    protected final Environment env;
    protected final ClientSecretCredential clientSecretCredential;
    protected final GraphServiceClient graphClient;

    public MSGraphClient(Environment env) {
        this.env = env;
        this.clientSecretCredential = new ClientSecretCredentialBuilder()
                .clientId(env.getConfig().sharePoint.clientId)
                .clientSecret(env.getConfig().sharePoint.clientSecret)
                .tenantId(env.getConfig().sharePoint.tenantId)
                .build();

        this.graphClient = new GraphServiceClient(clientSecretCredential, DEFAULT_SCOPE);
    }

    public GraphServiceClient getClient() {
        return this.graphClient;
    }

    // GET /sites/{rootSiteHostName}:/sites/{subSiteName}
    public Site getSubSite(String rootSiteHostname, String subSiteName) {
        // The SDK percent-encodes IDs (including ':' and '/'), so path-style addressing needs the raw URL.
        String url = GRAPH_BASE_URL + "/sites/" + rootSiteHostname + ":/sites/" + encodePath(subSiteName);
        return graphClient.sites().bySiteId(subSiteName).withUrl(url).get();
    }

    // GET /sites/{siteId}/drive/items
    public List<DriveItem> getSiteDriveItems(String siteId) {
        return getRootChildren(getSiteDriveId(siteId));
    }

    // GET /users/{userId}/drive/items
    public List<DriveItem> getDriveItems(String userId) {
        return getRootChildren(getUserDriveId(userId));
    }

    // GET /sites/{siteId}/drive/root:/path/to/file
    public InputStream getSiteDriveItemByPath(String siteId, String pathToFile) {
        return getInputStream(() -> getContentByPath(getSiteDriveId(siteId), pathToFile));
    }

    //GET /drives/{drive-id}/items/{item-id}/content
    public InputStream getDriveItemById(String userId, String driveItemId) {
        return getInputStream(() -> getContentById(getUserDriveId(userId), driveItemId));
    }

    //GET /drives/{drive-id}/root:/{item-path}
    public InputStream getDriveItemByPath(String driveId, String itemPath) {
        return getInputStream(() -> getContentByPath(driveId, itemPath));
    }

    // GET /groups/{group-id}/drive/items/{item-id}/content
    public InputStream getDriveItemByGroupIdAndItemId(String groupId, String itemId) {
        return getInputStream(() -> {
            String driveId = graphClient.groups().byGroupId(groupId).drive().get().getId();
            return getContentById(driveId, itemId);
        });
    }

    // GET /shares/{shareIdOrEncodedSharingUrl}/driveItem/content
    public InputStream getDriveItemBySharedId(String sharedId) {
        return getInputStream(() -> graphClient.shares().bySharedDriveItemId(sharedId).driveItem().content().get());
    }

    // GET /sites/{siteId}/drive/items/{item-id}/content
    public InputStream getDriveItemBySiteIdAndItemId(String siteId, String itemId) {
        return getInputStream(() -> getContentById(getSiteDriveId(siteId), itemId));
    }

    // SDK v6 dropped the /sites/{id}/drive/root shortcuts, so drive items are addressed through /drives/{drive-id}.
    private String getSiteDriveId(String siteId) {
        return graphClient.sites().bySiteId(siteId).drive().get().getId();
    }

    private String getUserDriveId(String userId) {
        return graphClient.users().byUserId(userId).drive().get().getId();
    }

    private List<DriveItem> getRootChildren(String driveId) {
        DriveItemCollectionResponse page = graphClient.drives().byDriveId(driveId).items().byDriveItemId("root")
                .children().get();
        List<DriveItem> driveItems = new LinkedList<>(page.getValue());

        while (page.getOdataNextLink() != null) {
            page = graphClient.drives().byDriveId(driveId).items().byDriveItemId("root")
                    .children().withUrl(page.getOdataNextLink()).get();
            driveItems.addAll(page.getValue());
        }
        return driveItems;
    }

    private InputStream getContentById(String driveId, String itemId) {
        return graphClient.drives().byDriveId(driveId).items().byDriveItemId(itemId).content().get();
    }

    // GET /drives/{drive-id}/root:/{path}:/content
    private InputStream getContentByPath(String driveId, String path) {
        String url = GRAPH_BASE_URL + "/drives/" + driveId + "/root:/" + encodePath(path) + ":/content";
        return graphClient.drives().byDriveId(driveId).items().byDriveItemId("root").content().withUrl(url).get();
    }

    // Percent-encodes each segment (ex: spaces to %20) while keeping the '/' separators.
    private static String encodePath(String path) {
        return Arrays.stream(path.split("/"))
                .map(segment -> URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20"))
                .collect(Collectors.joining("/"));
    }

    private InputStream getInputStream(Supplier<InputStream> request) {
        try {
            return request.get();
        } catch (ApiException e) {
            env.logJobError("Failed to execute request!", e.getMessage());
        }
        return null;
    }

}
