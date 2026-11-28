/**
 * MIT License
 * 
 * Copyright (c) 2018 - 2020 FormKiQ
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 * 
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.formkiq.stacks.api.handler;

import com.formkiq.aws.dynamodb.documents.DocumentArtifact;
import com.formkiq.aws.dynamodb.documents.DocumentRecord;
import com.formkiq.aws.dynamodb.model.DocumentTag;
import com.formkiq.aws.dynamodb.model.QueryRequest;
import com.formkiq.aws.dynamodb.model.SearchQuery;
import com.formkiq.aws.dynamodb.model.SearchResponseFields;
import com.formkiq.aws.dynamodb.model.SearchTagCriteria;
import com.formkiq.aws.dynamodb.objects.Objects;
import com.formkiq.aws.dynamodb.ApiAuthorization;
import com.formkiq.aws.services.lambda.ApiGatewayRequestEvent;
import com.formkiq.aws.services.lambda.ApiGatewayRequestEventUtil;
import com.formkiq.aws.services.lambda.ApiGatewayRequestHandler;
import com.formkiq.aws.services.lambda.ApiPagination;
import com.formkiq.aws.dynamodb.ApiPermission;
import com.formkiq.aws.services.lambda.ApiRequestHandlerResponse;
import com.formkiq.aws.services.lambda.JsonToObject;
import com.formkiq.aws.services.lambda.exceptions.BadException;
import com.formkiq.aws.dynamodb.cache.CacheService;
import com.formkiq.module.lambdaservices.AwsServiceCache;
import com.formkiq.module.typesense.TypeSenseService;
import com.formkiq.module.typesense.TypeSenseServiceExtension;
import com.formkiq.stacks.api.QueryRequestValidator;
import com.formkiq.stacks.dynamodb.DocumentRecordSetToMap;
import com.formkiq.stacks.dynamodb.DocumentSearchResult;
import com.formkiq.stacks.dynamodb.DocumentSearchResultToMap;
import com.formkiq.stacks.dynamodb.DocumentSearchService;
import com.formkiq.stacks.dynamodb.DocumentService;
import com.formkiq.stacks.dynamodb.SearchCountResult;
import com.formkiq.aws.dynamodb.base64.Pagination;
import com.formkiq.validation.ValidationBuilder;
import com.formkiq.validation.ValidationError;
import com.formkiq.validation.ValidationException;

import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.formkiq.aws.dynamodb.objects.Objects.notNull;
import static com.formkiq.stacks.dynamodb.DocumentSearchService.MAX_DOCUMENT_SEARCH;
import static software.amazon.awssdk.utils.StringUtils.isEmpty;

/** {@link ApiGatewayRequestHandler} for "/search". */
public class SearchRequestHandler implements ApiGatewayRequestHandler, ApiGatewayRequestEventUtil {

  /** Supported document search projections. */
  private enum DocumentSearchProjection {
    /** Return the bounded count of matching documents. */
    COUNT,
    /** Return matching documents. */
    DOCUMENTS
  }

  /** Maximum number of Document Ids that can be sent. */
  private static final int MAX_DOCUMENT_IDS = 100;

  /**
   * constructor.
   *
   */
  public SearchRequestHandler() {}

  private DocumentSearchProjection getProjection(final ApiGatewayRequestEvent event)
      throws BadException {
    String projection = event.getQueryStringParameter("projection");

    if (projection == null) {
      return DocumentSearchProjection.DOCUMENTS;
    }

    try {
      return DocumentSearchProjection.valueOf(projection.toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new BadException("Unsupported projection '" + projection + "'");
    }
  }

  @Override
  public String getRequestUrl() {
    return "/search";
  }

  @Override
  public Optional<ApiPermission> getRequiredPermission(final String method) {
    return "post".equalsIgnoreCase(method) ? Optional.of(ApiPermission.READ_DOCUMENTS)
        : ApiGatewayRequestHandler.super.getRequiredPermission(method);
  }

  /**
   * Get Response Tags.
   * 
   * @param documentService {@link DocumentService}
   * @param siteId {@link String}
   * @param responseFields {@link SearchResponseFields}
   * @param documents {@link List} {@link DocumentSearchResult}
   * @return {@link Map}
   */
  private Map<String, Collection<DocumentTag>> getResponseTags(
      final DocumentService documentService, final String siteId,
      final SearchResponseFields responseFields, final List<DocumentSearchResult> documents) {

    Map<String, Collection<DocumentTag>> map = Collections.emptyMap();

    if (responseFields != null && !notNull(responseFields.tags()).isEmpty()) {

      Set<String> documentIds =
          documents.stream().map(a -> a.documentRecord().documentId()).collect(Collectors.toSet());

      map = documentService.findDocumentsTags(siteId, documentIds, responseFields.tags());
    }

    return map;
  }

  private void includeChildDocuments(final String siteId, final DocumentService documentService,
      final List<Map<String, Object>> documents) {
    Collection<String> parentIds =
        documents.stream().filter(doc -> !Boolean.TRUE.equals(doc.get("folder")))
            .map(doc -> (String) doc.get("documentId")).filter(java.util.Objects::nonNull)
            .collect(Collectors.toSet());

    Map<String, List<DocumentRecord>> children =
        documentService.findChildDocuments(siteId, parentIds);
    Map<String, List<Map<String, Object>>> responseChildren = new HashMap<>();

    if (!children.isEmpty()) {
      DocumentRecordSetToMap toMap = new DocumentRecordSetToMap();
      children.forEach((parentId, records) -> responseChildren.put(parentId,
          records.stream().map(toMap::apply).toList()));
    }

    documents.forEach(doc -> doc.put("documents",
        responseChildren.getOrDefault((String) doc.get("documentId"), List.of())));
  }

  private boolean isIncludeChildDocuments(final ApiGatewayRequestEvent event) {
    return "true".equalsIgnoreCase(event.getQueryStringParameter("includeChildDocuments"));
  }

  /**
   * Merge Response Tags into Response.
   * 
   * @param documents {@link List} of document response maps
   * @param responseTags {@link Map} {@link DocumentTag}
   */
  private void mergeResponseTags(final List<Map<String, Object>> documents,
      final Map<String, Collection<DocumentTag>> responseTags) {

    if (!responseTags.isEmpty()) {

      documents.forEach(doc -> {

        Collection<DocumentTag> tags = notNull(responseTags.get((String) doc.get("documentId")));

        Map<String, Object> map = new HashMap<>();

        tags.forEach(tag -> {
          if (tag.getValues() != null) {
            map.put(tag.getKey(), tag.getValues());
          } else {
            map.put(tag.getKey(), tag.getValue());
          }
        });

        doc.put("tags", map);
      });
    }
  }

  @Override
  public ApiRequestHandlerResponse post(final ApiGatewayRequestEvent event,
      final ApiAuthorization authorization, final AwsServiceCache awsservice) throws Exception {

    QueryRequest q = JsonToObject.fromJson(awsservice, event, QueryRequest.class);
    q = validatePost(q);

    DocumentSearchProjection projection = getProjection(event);
    validateProjection(event, q, projection);

    Collection<String> documentIds = q.query().documentIds();
    if (!Objects.isEmpty(documentIds) && documentIds.size() > MAX_DOCUMENT_IDS) {
      throw new BadException("Maximum number of DocumentIds is " + MAX_DOCUMENT_IDS);
    }

    String siteId = authorization.getSiteId();
    DocumentSearchService documentSearchService =
        awsservice.getExtension(DocumentSearchService.class);

    if (projection == DocumentSearchProjection.COUNT) {
      SearchCountResult result =
          documentSearchService.count(siteId, q.query(), MAX_DOCUMENT_SEARCH);
      return ApiRequestHandlerResponse.builder().ok()
          .body(Map.of("count", result.count(), "truncated", result.truncated())).build();
    }

    DocumentService documentService = awsservice.getExtension(DocumentService.class);
    CacheService cacheService = awsservice.getExtension(CacheService.class);
    ApiPagination pagination = null;
    String nextToken = null;
    int limit;

    if (!Objects.isEmpty(documentIds)) {
      limit = documentIds.size();
    } else {
      pagination = getPagination(cacheService, event);
      nextToken = pagination != null ? pagination.getNextToken() : null;
      limit = pagination != null ? pagination.getLimit() : getLimit(awsservice.getLogger(), event);
    }

    Pagination<DocumentSearchResult> results =
        query(awsservice, documentSearchService, siteId, q, nextToken, limit);

    List<DocumentSearchResult> searchResults = subList(results.getResults(), limit);

    Map<String, Collection<DocumentTag>> responseTags =
        getResponseTags(documentService, siteId, q.responseFields(), searchResults);
    List<Map<String, Object>> documents =
        searchResults.stream().map(new DocumentSearchResultToMap()).toList();
    mergeResponseTags(documents, responseTags);
    if (!documents.isEmpty() && isIncludeChildDocuments(event)) {
      includeChildDocuments(siteId, documentService, documents);
    }

    ApiPagination current =
        createPagination(cacheService, event, pagination, results.getNextToken(), limit);
    Map<String, Object> map = new HashMap<>();
    map.put("documents", documents);
    map.put("previous", current.getPrevious());
    map.put("next", current.hasNext() ? current.getNext() : null);
    map.put("truncated", results.isTruncated());

    return ApiRequestHandlerResponse.builder().ok().body(map).build();
  }

  /**
   * Query Typesense or DynamoDb.
   * 
   * @param awsservice {@link AwsServiceCache}
   * @param documentSearchService {@link DocumentSearchService}
   * @param siteId {@link String}
   * @param q {@link QueryRequest}
   * @param nextToken {@link String}
   * @param limit int
   * @return {@link Pagination} {@link DocumentSearchResult}
   * @throws IOException IOException
   * @throws BadException BadException
   * @throws ValidationException ValidationException
   */
  private Pagination<DocumentSearchResult> query(final AwsServiceCache awsservice,
      final DocumentSearchService documentSearchService, final String siteId, final QueryRequest q,
      final String nextToken, final int limit)
      throws IOException, BadException, ValidationException {

    String text = q.query().text();
    Pagination<DocumentSearchResult> results;

    if (!isEmpty(text)) {

      if (isEmpty(awsservice.environment("TYPESENSE_HOST"))
          || !TypeSenseServiceExtension.isConfigured(awsservice)) {
        throw new BadException("Typesense Fulltext search is not Enabled");
      }

      DocumentService docService = awsservice.getExtension(DocumentService.class);
      TypeSenseService ts = awsservice.getExtension(TypeSenseService.class);

      List<String> documentIds = ts.searchFulltext(siteId, text, limit);
      List<DocumentArtifact> documents =
          documentIds.stream().map(d -> DocumentArtifact.of(d, null)).toList();

      List<DocumentRecord> list = docService.findDocuments(siteId, documents);
      List<DocumentSearchResult> searchResults =
          list != null ? list.stream().map(DocumentSearchResult::new).toList()
              : Collections.emptyList();

      results = new Pagination<>(searchResults);

    } else {

      results =
          documentSearchService.search(siteId, q.query(), q.responseFields(), nextToken, limit);
    }

    return results;
  }

  private QueryRequest validatePost(final QueryRequest q) throws ValidationException {
    QueryRequestValidator validator = new QueryRequestValidator();
    Collection<ValidationError> errors = validator.validation(q);
    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }

    if (q.query() != null && q.query().tags() != null && q.query().tags().size() == 1) {
      SearchTagCriteria tag = q.query().tags().getFirst();
      return new QueryRequest()
          .query(new SearchQuery(null, null, null, null, tag, null, null, null, null))
          .responseFields(q.responseFields());
    }

    return q;
  }

  private void validateProjection(final ApiGatewayRequestEvent event, final QueryRequest q,
      final DocumentSearchProjection projection) throws ValidationException {

    ValidationBuilder vb = new ValidationBuilder();

    if (projection == DocumentSearchProjection.COUNT) {
      Map<String, String> parameters = getQueryParameterMap(event);

      for (String parameter : List.of("limit", "next", "previous")) {
        if (parameters.containsKey(parameter)) {
          vb.addError(null, "projection=COUNT cannot be combined with '" + parameter + "'");
        }
      }

      if (q.responseFields() != null) {
        vb.addError(null, "projection=COUNT cannot be combined with 'responseFields'");
      }

      if (!isEmpty(q.query().text())) {
        vb.addError(null, "projection=COUNT is not supported for text search");
      }
    }

    vb.check();
  }
}
