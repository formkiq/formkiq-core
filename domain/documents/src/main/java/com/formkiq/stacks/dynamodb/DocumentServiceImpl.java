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
package com.formkiq.stacks.dynamodb;

import com.formkiq.aws.dynamodb.ApiPermission;
import com.formkiq.aws.dynamodb.AttributeValueToMap;
import com.formkiq.aws.dynamodb.BatchGetConfig;
import com.formkiq.aws.dynamodb.DbKeys;
import com.formkiq.aws.dynamodb.DeleteResult;
import com.formkiq.aws.dynamodb.DeleteResults;
import com.formkiq.aws.dynamodb.DynamoDbConnectionBuilder;
import com.formkiq.aws.dynamodb.DynamoDbKey;
import com.formkiq.aws.dynamodb.DynamoDbQueryBuilder;
import com.formkiq.aws.dynamodb.DynamoDbService;
import com.formkiq.aws.dynamodb.DynamoDbServiceImpl;
import com.formkiq.aws.dynamodb.DynamodbRecordKeyPredicate;
import com.formkiq.aws.dynamodb.DynamodbRecordTx;
import com.formkiq.aws.dynamodb.QueryConfig;
import com.formkiq.aws.dynamodb.QueryResult;
import com.formkiq.aws.dynamodb.ReadRequestBuilder;
import com.formkiq.aws.dynamodb.SiteIdKeyGenerator;
import com.formkiq.aws.dynamodb.WriteRequestBuilder;
import com.formkiq.aws.dynamodb.WriteRequestOperations;
import com.formkiq.aws.dynamodb.attributes.AttributeAccessApproval;
import com.formkiq.aws.dynamodb.attributes.AttributeDerivedType;
import com.formkiq.aws.dynamodb.base64.StringToMapAttributeValue;
import com.formkiq.aws.dynamodb.builder.DynamoDbTypes;
import com.formkiq.aws.dynamodb.documentattributes.DocumentAttributeEntityKeyValue;
import com.formkiq.aws.dynamodb.documentattributes.DocumentAttributeHasRetentionMode;
import com.formkiq.aws.dynamodb.documentattributes.QueryDocumentAttributesByKey;
import com.formkiq.aws.dynamodb.documents.AttributeValueToDocumentArtifact;
import com.formkiq.aws.dynamodb.documents.DeleteDocumentQuery;
import com.formkiq.aws.dynamodb.documents.DeleteSoftDeletedDocumentArtifactsQuery;
import com.formkiq.aws.dynamodb.documents.DocumentArtifact;
import com.formkiq.aws.dynamodb.documents.DocumentRecord;
import com.formkiq.aws.dynamodb.documents.DocumentRecordBuilder;
import com.formkiq.aws.dynamodb.documents.DocumentRecordToDocumentRecordBuilder;
import com.formkiq.aws.dynamodb.documents.DocumentRestoreMoveAttributeFunction;
import com.formkiq.aws.dynamodb.documents.ExistsDocumentById;
import com.formkiq.aws.dynamodb.documents.FindDocumentById;
import com.formkiq.aws.dynamodb.documents.GetChildDocumentsQuery;
import com.formkiq.aws.dynamodb.documents.GetDocumentArtifactsQuery;
import com.formkiq.aws.dynamodb.documents.GetSoftDeletedDocumentsQuery;
import com.formkiq.aws.dynamodb.documents.SoftDeleteDocumentQuery;
import com.formkiq.aws.dynamodb.documents.StoredDerivedAttribute;
import com.formkiq.aws.dynamodb.entity.EntityRecord;
import com.formkiq.aws.dynamodb.entity.FindEntityById;
import com.formkiq.aws.dynamodb.entity.PresetEntity;
import com.formkiq.aws.dynamodb.entity.RetentionDispositionCompositeAttribute;
import com.formkiq.aws.dynamodb.entity.RetentionMode;
import com.formkiq.aws.dynamodb.folders.GetFolderFileByDocumentIdFind;
import com.formkiq.aws.dynamodb.folders.PathToFolderIndexRecords;
import com.formkiq.aws.dynamodb.model.DocumentRecordSet;
import com.formkiq.aws.dynamodb.model.DocumentTag;
import com.formkiq.aws.dynamodb.model.DocumentTagRecord;
import com.formkiq.aws.dynamodb.model.DocumentTagRecordBuilder;
import com.formkiq.aws.dynamodb.model.DocumentTagType;
import com.formkiq.aws.dynamodb.objects.DateUtil;
import com.formkiq.aws.dynamodb.objects.Objects;
import com.formkiq.aws.dynamodb.objects.Strings;
import com.formkiq.aws.dynamodb.attributes.AttributeDataType;
import com.formkiq.aws.dynamodb.attributes.AttributeKeyReserved;
import com.formkiq.stacks.dynamodb.attributes.AttributeRecord;
import com.formkiq.stacks.dynamodb.attributes.AttributeService;
import com.formkiq.stacks.dynamodb.attributes.AttributeServiceDynamodb;
import com.formkiq.aws.dynamodb.attributes.AttributeType;
import com.formkiq.stacks.dynamodb.attributes.AttributeValidation;
import com.formkiq.stacks.dynamodb.attributes.AttributeValidationType;
import com.formkiq.aws.dynamodb.attributes.AttributeValidationAccess;
import com.formkiq.stacks.dynamodb.attributes.AttributeValidator;
import com.formkiq.stacks.dynamodb.attributes.AttributeValidatorImpl;
import com.formkiq.stacks.dynamodb.attributes.DocumentAttributeKeyPredicate;
import com.formkiq.aws.dynamodb.documentattributes.DocumentAttributeRecord;
import com.formkiq.stacks.dynamodb.attributes.DocumentAttributeRecordPredicate;
import com.formkiq.stacks.dynamodb.attributes.DocumentAttributeRecordToMap;
import com.formkiq.stacks.dynamodb.attributes.DocumentAttributeRecordsToSchemaAttributes;
import com.formkiq.aws.dynamodb.documentattributes.DocumentAttributeValueType;
import com.formkiq.aws.dynamodb.base64.Pagination;
import com.formkiq.stacks.dynamodb.documents.DocumentPublicationRecord;
import com.formkiq.aws.dynamodb.folders.FindFolderParentByPath;
import com.formkiq.stacks.dynamodb.folders.FolderIndexProcessor;
import com.formkiq.stacks.dynamodb.folders.FolderIndexProcessorImpl;
import com.formkiq.aws.dynamodb.folders.FolderIndexRecord;
import com.formkiq.stacks.dynamodb.folders.FolderIndexRecordExtended;
import com.formkiq.stacks.dynamodb.schemas.Schema;
import com.formkiq.stacks.dynamodb.schemas.SchemaAttributes;
import com.formkiq.stacks.dynamodb.schemas.SchemaService;
import com.formkiq.stacks.dynamodb.schemas.SchemaServiceDynamodb;
import com.formkiq.validation.ValidationChecks;
import com.formkiq.validation.ValidationError;
import com.formkiq.validation.ValidationErrorImpl;
import com.formkiq.validation.ValidationException;
import com.formkiq.validation.ResponseStatusValidationError;
import com.formkiq.urls.HttpStatus;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.AttributeValueUpdate;
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.KeysAndAttributes;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.formkiq.aws.dynamodb.SiteIdKeyGenerator.createDatabaseKey;
import static com.formkiq.aws.dynamodb.SiteIdKeyGenerator.resetDatabaseKey;
import static com.formkiq.aws.dynamodb.attributes.AttributeKeyReserved.RETENTION_POLICY;
import static com.formkiq.aws.dynamodb.attributes.AttributeKeyReserved.RETENTION_START_DATE_SOURCE_TYPE;
import static com.formkiq.aws.dynamodb.documents.DocumentDeleteMoveAttributeFunction.SOFT_DELETE;
import static com.formkiq.aws.dynamodb.entity.RetentionStartDateSourceType.DATE_LAST_MODIFIED;
import static com.formkiq.aws.dynamodb.objects.Objects.concat;
import static com.formkiq.aws.dynamodb.objects.Objects.last;
import static com.formkiq.aws.dynamodb.objects.Objects.notNull;
import static com.formkiq.aws.dynamodb.objects.Strings.isEmpty;
import static com.formkiq.stacks.dynamodb.attributes.AttributeRecord.ATTR;
import static software.amazon.awssdk.services.dynamodb.model.AttributeValue.fromS;

/** Implementation of the {@link DocumentService}. */
public final class DocumentServiceImpl implements DocumentService, DbKeys {

  /** Maximum number of Records DynamoDb can be queries for at a time. */
  private static final int MAX_QUERY_RECORDS = 100;
  /** Maximum number of concurrent DynamoDB child link queries per search request. */
  private static final int MAX_CONCURRENT_CHILD_QUERIES = 8;
  /** Prediciate CompositeKey. */
  private static final DocumentAttributeRecordPredicate PREDICIATE_COMPOSITE_KEY =
      new DocumentAttributeRecordPredicate(DocumentAttributeValueType.COMPOSITE_STRING);
  /** {@link AttributeService}. */
  private final AttributeService attributeService;
  /** {@link AttributeValidator}. */
  private final AttributeValidator attributeValidator;
  /** {@link DynamoDbClient}. */
  private final DynamoDbClient dbClient;
  /** {@link DynamoDbService}. */
  private final DynamoDbService dbService;
  /** {@link SimpleDateFormat} in ISO Standard format. */
  private final SimpleDateFormat df = DateUtil.getIsoDateFormatter();
  /** Documents Table Name. */
  private final String documentTableName;
  /** {@link FolderIndexProcessor}. */
  private final FolderIndexProcessor folderIndexProcessor;
  /** {@link GlobalIndexService}. */
  private final GlobalIndexService indexWriter;
  /** {@link SchemaService}. */
  private final SchemaService schemaService;
  /** {@link DocumentVersionService}. */
  private final DocumentVersionService versionsService;
  /** {@link SimpleDateFormat} YYYY-mm-dd format. */
  private final SimpleDateFormat yyyymmddFormat;
  /** {@link DateTimeFormatter}. */
  private final DateTimeFormatter yyyymmddFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
  /** {@link DocumentServiceInterceptor}. */
  private final DocumentServiceInterceptor interceptor;
  /** {@link Collection} {@link PresetEntity}. */
  private final Collection<PresetEntity> presets;
  /** Document Storage Service. */
  private final DocumentStorageService documentStorage;
  /** Last Short Date. */
  private String lastShortDate = null;

  /**
   * constructor.
   * 
   * @param connection {@link DynamoDbConnectionBuilder}
   * @param documentsTable {@link String}
   * @param presetsEntities {@link Collection} {@link PresetEntity}
   * @param documentVersionsService {@link DocumentVersionService}
   * @param documentServiceInterceptor {@link DocumentServiceInterceptor}
   * @param documentStorageService {@link DocumentStorageService}
   * @param parentLastModifiedUpdateIntervalMs long
   */
  public DocumentServiceImpl(final DynamoDbConnectionBuilder connection,
      final String documentsTable, final Collection<PresetEntity> presetsEntities,
      final DocumentVersionService documentVersionsService,
      final DocumentServiceInterceptor documentServiceInterceptor,
      final DocumentStorageService documentStorageService,
      final long parentLastModifiedUpdateIntervalMs) {

    if (documentsTable == null) {
      throw new IllegalArgumentException("'documentsTable' is null");
    }

    this.documentStorage = documentStorageService;
    this.presets = presetsEntities;
    this.interceptor = documentServiceInterceptor;
    this.indexWriter = new GlobalIndexService(connection, documentsTable);
    this.versionsService = documentVersionsService;
    this.dbClient = connection.build();
    this.documentTableName = documentsTable;
    this.dbService = new DynamoDbServiceImpl(connection, documentsTable);
    this.folderIndexProcessor =
        new FolderIndexProcessorImpl(this.dbService, parentLastModifiedUpdateIntervalMs);
    this.attributeValidator = new AttributeValidatorImpl(this.dbService);
    this.attributeService = new AttributeServiceDynamodb(this.dbService);
    this.yyyymmddFormat = new SimpleDateFormat("yyyy-MM-dd");
    this.schemaService = new SchemaServiceDynamodb(this.dbService);

    TimeZone tz = TimeZone.getTimeZone("UTC");
    this.yyyymmddFormat.setTimeZone(tz);
  }

  @Override
  public void addFolderIndex(final String siteId, final String path, final String userId) {

    Date now = new Date();

    List<FolderIndexRecordExtended> list =
        this.folderIndexProcessor.get(siteId, path, "folder", userId, now);
    List<Map<String, AttributeValue>> folderIndex =
        list.stream().filter(FolderIndexRecordExtended::isChanged)
            .map(r -> r.record().getAttributes(siteId)).collect(Collectors.toList());

    WriteRequestBuilder writeBuilder =
        new WriteRequestBuilder().appends(this.documentTableName, folderIndex);

    writeBuilder.batchWriteItem(this.dbClient);
  }

  @Override
  public void addTags(final String siteId, final DocumentArtifact document,
      final Collection<DocumentTagRecord> tags, final String timeToLive) {
    DocumentRecord documentRecord = new FindDocumentById().find(dbService, siteId, document);
    ValidationChecks.checkNotNull("document", documentRecord);

    validateDocumentPath(siteId, documentRecord.path(), null);
    addTags(siteId, Map.of(document, tags), timeToLive);
  }

  @Override
  public void addTags(final String siteId,
      final Map<DocumentArtifact, Collection<DocumentTagRecord>> tags, final String timeToLive) {

    Collection<String> tagKeys = new HashSet<>();
    List<Map<String, AttributeValue>> items = new ArrayList<>();

    for (Map.Entry<DocumentArtifact, Collection<DocumentTagRecord>> e : tags.entrySet()) {
      List<Map<String, AttributeValue>> attributes =
          getSaveTagsAttributes(siteId, e.getKey(), e.getValue());
      items.addAll(attributes);

      tagKeys.addAll(e.getValue().stream().map(DocumentTagRecord::tagKey).toList());
    }

    if (!items.isEmpty()) {

      WriteRequestBuilder writeBuilder =
          new WriteRequestBuilder().appends(this.documentTableName, items);

      writeBuilder.batchWriteItem(this.dbClient);

      this.indexWriter.writeTagIndex(siteId, tagKeys);
    }
  }

  private DocumentRecordBuilder buildDocumentRecord(final String siteId, final DocumentRecord item,
      final String parentDocumentId, final SaveDocumentOptions options) {

    DocumentArtifact documentArtifact = DocumentArtifact.of(item.documentId(), item.artifactId());

    DocumentRecordBuilder builder =
        new DocumentRecordToDocumentRecordBuilder().apply(parentDocumentId, item);

    if (!isEmpty(options.timeToLive())) {
      builder.timeToLive(options.timeToLive());
    }

    DocumentRecord previous = findDocument(siteId, documentArtifact);
    boolean saveDocumentDate = parentDocumentId == null && documentArtifact.artifactId() == null;
    builder.gsi1(saveDocumentDate);

    if (previous != null) {
      builder.lastModifiedDate(new Date());
      builder.setDefaultValues(previous);
    } else if (documentArtifact.artifactId() == null && item.hasArtifacts() == null) {
      builder.hasArtifacts(Boolean.FALSE);
    }

    return builder;
  }

  private Set<String> createAttributeKeys(final Collection<DocumentAttributeRecord> attributes) {
    return attributes.stream().map(a -> a.pk(null) + "#" + a.sk()).collect(Collectors.toSet());
  }

  private DocumentAttributeRecordListBuilder createAttributeListBuilder(final String siteId,
      final DocumentArtifact document, final DocumentRecord item,
      final Collection<DocumentAttributeRecord> attributes,
      final AttributeValidationAccess validationAccess) {

    var listBuilder = new DocumentAttributeRecordListBuilder();

    var storedDerivedAttributes = createStoredDerivedAttributes(siteId, item, attributes);
    var newAttributes =
        Stream.concat(storedDerivedAttributes.stream(), attributes.stream()).toList();

    var previousAllAttributes = findAllAttributes(siteId, document);

    var previousAttributes =
        previousAllAttributes.stream().filter(Predicate.not(PREDICIATE_COMPOSITE_KEY)).toList();

    var attributesToBeDeleted =
        getAttributesToBeDeleted(validationAccess, newAttributes, previousAttributes);

    var previousCompositeKeys =
        previousAllAttributes.stream().filter(PREDICIATE_COMPOSITE_KEY).toList();

    if (attributesToBeDeleted.stream()
        .noneMatch(a -> RETENTION_POLICY.getKey().equals(a.getKey()))) {
      previousCompositeKeys = previousCompositeKeys.stream()
          .filter(a -> !a.getKey().startsWith(RETENTION_POLICY.getKey())).toList();
    }

    listBuilder.setNewAttributes(newAttributes);
    listBuilder.setPreviousAttributes(previousAttributes);
    listBuilder.setToBeDeletedAttributes(attributesToBeDeleted);
    listBuilder.setPreviousCompositeKeys(previousCompositeKeys);
    listBuilder.setPreviousAllAttributes(previousAllAttributes);

    return listBuilder;
  }

  private DocumentRecordSet createChildDocumentLink(final String siteId,
      final String parentDocumentId, final DocumentRecordSet childDoc) {

    DocumentRecord child = childDoc.documentRecord();
    DocumentRecord link =
        DocumentRecord.builder().documentId(child.documentId()).parentDocumentId(parentDocumentId)
            .insertedDate(child.insertedDate()).belongsToDocumentId(parentDocumentId)
            .timeToLive(child.timeToLive()).userId(child.userId()).build(siteId);

    return new DocumentRecordSet(link, null, null, null);
  }

  private FolderIndexRecord createDocumentPath(final String siteId, final String documentId,
      final String documentPath) {

    FolderIndexRecord folderIndexRecord;

    List<FolderIndexRecord> folders = this.folderIndexProcessor.createFolders(siteId, documentPath);

    FolderIndexRecord folder = last(folders);
    folderIndexRecord =
        this.folderIndexProcessor.addFileToFolder(siteId, documentId, folder, documentPath);

    return folderIndexRecord;
  }

  private FolderIndexRecord createFolders(final String siteId, final String documentId,
      final DocumentRecordBuilder builder, final String documentPath) {

    boolean pathStartsWithSlash = documentPath.startsWith("/");

    List<FolderIndexRecord> folders = this.folderIndexProcessor.createFolders(siteId, documentPath);
    FolderIndexRecord pathRecord =
        this.folderIndexProcessor.addFileToFolder(siteId, documentId, last(folders), documentPath);

    String path =
        Stream.concat(folders.stream().map(FolderIndexRecord::path), Stream.of(pathRecord.path()))
            .collect(Collectors.joining("/"));
    builder.path(pathStartsWithSlash ? "/" + path : path);

    return pathRecord;
  }

  private DocumentRecordSet createRootDocumentRecordSet(final String siteId,
      final DocumentRecord documentRecord) {
    var record =
        DocumentRecord.builder().document(DocumentArtifact.of(documentRecord.documentId(), null))
            .path(documentRecord.path()).userId(documentRecord.userId()).hasArtifacts(Boolean.TRUE)
            .build(siteId);
    return new DocumentRecordSet(record, null, null, null);
  }

  /**
   * Build DynamoDB Search Map.
   *
   * @param siteId {@link String}
   * @param pk {@link String}
   * @param skMin {@link String}
   * @param skMax {@link String}
   * @return {@link Map}
   */
  private Map<String, String> createSearchMap(final String siteId, final String pk,
      final String skMin, final String skMax) {
    Map<String, String> map = new HashMap<>();
    map.put("pk", createDatabaseKey(siteId, pk));
    map.put("skMin", skMin);
    map.put("skMax", skMax);

    return map;
  }

  private Collection<DocumentAttributeRecord> createStoredDerivedAttributes(final String siteId,
      final DocumentRecord item, final Collection<DocumentAttributeRecord> newAttributes) {

    var o = newAttributes.stream().filter(a -> RETENTION_POLICY.getKey().equals(a.getKey()))
        .findFirst();

    Collection<DocumentAttributeRecord> list = new ArrayList<>();

    o.ifPresent(dar -> {

      var p =
          presets.stream().filter(pp -> RETENTION_POLICY.getKey().equals(pp.getName())).findFirst();

      if (p.isPresent()) {

        var entityRecord = getEntityRecord(siteId, dar);

        if (entityRecord != null) {

          p.get().getDerivedAttributes().forEach(da -> {
            if (da instanceof StoredDerivedAttribute) {
              DocumentAttributeRecord der =
                  da.getDocumentAttributeRecord(entityRecord, item, newAttributes);
              list.add(der);

            }
          });
        }
      }
    });

    return list;
  }

  /**
   * Delete Record.
   *
   * @param key {@link Map}
   */
  private void delete(final Map<String, AttributeValue> key) {
    DeleteItemRequest deleteItemRequest =
        DeleteItemRequest.builder().tableName(this.documentTableName).key(key).build();

    this.dbClient.deleteItem(deleteItemRequest);
  }

  @Override
  public boolean deleteDocument(final String siteId, final DocumentArtifact document,
      final boolean softDelete) {

    validateCanDeleteDocument(siteId, document);

    var query =
        softDelete ? new SoftDeleteDocumentQuery(document) : new DeleteDocumentQuery(document);

    DeleteResults deleted = query.delete(dbService, siteId);

    if (!softDelete && deleted.deleted() && document.artifactId() == null) {
      this.versionsService.deleteAllVersionIds(siteId, document);
    }

    if (deleted.deleted() && document.artifactId() != null) {
      updateDocumentHasArtifactsAfterArtifactDelete(siteId, document, softDelete);
    }

    // check if folder index exists
    if (!deleted.deleted() && document.artifactId() == null) {
      var index = new GetFolderFileByDocumentIdFind().find(dbService, dbService.getTableName(),
          siteId, document.documentId());
      if (index != null) {
        DeleteResult del = dbService.deleteItem(index.buildKey(siteId).key());
        deleted = new DeleteResults(del.isDelete(), Collections.emptyList());
      }
    }

    processDeleteDocumentAudit(siteId, document, softDelete, deleted);

    return deleted.deleted();
  }

  @Override
  public List<DocumentAttributeRecord> deleteDocumentAttribute(final String siteId,
      final DocumentArtifact document, final String attributeKey,
      final AttributeValidationType validation, final AttributeAccessApproval accessApproval)
      throws ValidationException {
    Collection<DocumentAttributeRecord> allDocumentAttributes = findAllAttributes(siteId, document);
    List<DocumentAttributeRecord> documentAttributes = allDocumentAttributes.stream().filter(a -> {

      boolean match = a.getKey().equals(attributeKey);

      if (PREDICIATE_COMPOSITE_KEY.test(a)) {
        for (String s : a.getKey().split(DbKeys.COMPOSITE_KEY_DELIM)) {
          if (attributeKey.equals(s)) {
            match = true;
            break;
          }
        }
      }

      return match;
    }).toList();

    Collection<DocumentAttributeRecord> effectiveAttributes =
        allDocumentAttributes.stream().filter(Predicate.not(documentAttributes::contains)).toList();
    AttributeAccessApproval resolvedAccessApproval =
        resolveAccessApproval(accessApproval, effectiveAttributes);

    if (!AttributeValidationType.NONE.equals(validation)) {
      Schema schema = getSchame(siteId);
      Collection<ValidationError> errors = this.attributeValidator.validateDeleteAttribute(schema,
          siteId, attributeKey, resolvedAccessApproval);
      if (!errors.isEmpty()) {
        throw new ValidationException(errors);
      }
    }

    deleteStorageObjectLock(siteId, document, documentAttributes);

    WriteRequestBuilder batchWriter = new WriteRequestBuilder();
    deleteDocumentAttributes(batchWriter, siteId, documentAttributes);

    if (batchWriter.batchWriteItem(this.dbClient)) {
      deleteDocumentAttributesInterceptor(siteId, document, documentAttributes);
    }

    return documentAttributes;
  }

  private void deleteDocumentAttributes(final WriteRequestBuilder batchWriter, final String siteId,
      final Collection<DocumentAttributeRecord> documentAttributes) {

    List<DynamoDbKey> keys = documentAttributes.stream().map(a -> a.buildKey(siteId)).toList();
    batchWriter.appendDeletes(this.documentTableName, keys);
  }

  private void deleteDocumentAttributesInterceptor(final String siteId,
      final DocumentArtifact document,
      final Collection<DocumentAttributeRecord> documentAttributes) {
    if (this.interceptor != null) {
      AttributeValueToMap toMap = new AttributeValueToMap();
      documentAttributes.forEach(a -> this.interceptor.deleteDocumentAttribute(siteId, document,
          false, toMap.apply(a.getAttributes(siteId))));
    }
  }

  @Override
  public boolean deleteDocumentAttributeValue(final String siteId, final DocumentArtifact document,
      final String attributeKey, final String attributeValue,
      final AttributeAccessApproval accessApproval) throws ValidationException {
    var documentAttributeRecord =
        new DocumentAttributeRecord().setDocument(document).setKey(attributeKey)
            .setStringValue(attributeValue).setValueType(DocumentAttributeValueType.STRING);

    var attributeDataType = getAttributeDataType(siteId, attributeKey);

    if (AttributeDataType.JSON.equals(attributeDataType)) {
      throw ValidationException.builder()
          .error(attributeKey, "JSON attributes must be deleted by attribute key.").build();
    }

    if (AttributeDataType.DATE.equals(attributeDataType)) {
      var dateValue = getAttributeValueAsDate(attributeKey, attributeValue);
      documentAttributeRecord.setDateValue(dateValue).setValueType(DocumentAttributeValueType.DATE);
    }

    Collection<DocumentAttributeRecord> allDocumentAttributes = findAllAttributes(siteId, document);
    var deletedAttributePredicate =
        new DynamodbRecordKeyPredicate(List.of(documentAttributeRecord));
    Collection<DocumentAttributeRecord> effectiveAttributes =
        allDocumentAttributes.stream().filter(Predicate.not(deletedAttributePredicate)).toList();
    AttributeAccessApproval resolvedAccessApproval =
        resolveAccessApproval(accessApproval, effectiveAttributes);

    var schema = getSchame(siteId);
    var errors = this.attributeValidator.validateDeleteAttributeValue(schema, siteId, attributeKey,
        attributeValue, resolvedAccessApproval);

    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }

    return this.dbService
        .deleteItem(Map.of(PK, documentAttributeRecord.fromS(documentAttributeRecord.pk(siteId)),
            SK, documentAttributeRecord.fromS(documentAttributeRecord.sk())));
  }

  @Override
  public void deleteDocumentFormat(final String siteId, final String documentId,
      final String contentType) {
    delete(keysDocumentFormats(siteId, documentId, contentType));
  }

  @Override
  public void deleteDocumentTag(final String siteId, final DocumentArtifact document,
      final String tagKey) {
    var key = new DocumentTagRecordBuilder().document(document).tagKey(tagKey).buildKey(siteId);
    dbService.deleteItem(key);
  }

  @Override
  public void deleteDocumentTags(final String siteId, final DocumentArtifact document) {

    String nextToken = null;

    do {
      Pagination<DocumentTag> pr = findDocumentTags(siteId, document, nextToken, MAX_RESULTS);

      for (DocumentTag tag : pr.getResults()) {
        deleteDocumentTag(siteId, document, tag.getKey());
      }

      nextToken = pr.getNextToken();

    } while (nextToken != null);
  }

  @Override
  public void deletePreset(final String siteId, final String id) {
    deletePresetTags(siteId, id);
    delete(keysPreset(siteId, id));
  }

  @Override
  public void deletePresets(final String siteId, final String type) {
    String nextToken = null;

    do {
      Pagination<Preset> pr = findPresets(siteId, null, type, null, nextToken, MAX_RESULTS);

      for (Preset p : pr.getResults()) {
        deletePreset(siteId, p.getId());
      }

      nextToken = pr.getNextToken();

    } while (nextToken != null);

  }

  @Override
  public void deletePresetTag(final String siteId, final String id, final String tag) {
    delete(keysPresetTag(siteId, id, tag));
  }

  @Override
  public void deletePresetTags(final String siteId, final String id) {
    String nextToken = null;

    do {
      Pagination<PresetTag> pr = findPresetTags(siteId, id, nextToken, MAX_RESULTS);

      for (PresetTag tag : pr.getResults()) {
        deletePresetTag(siteId, id, tag.getKey());
      }

      nextToken = pr.getNextToken();

    } while (nextToken != null);

  }

  @Override
  public boolean deletePublishDocument(final String siteId, final String documentId) {

    DocumentPublicationRecord r0 = new DocumentPublicationRecord().setDocumentId(documentId);

    DocumentAttributeRecord r1 =
        new DocumentAttributeRecord().setDocument(DocumentArtifact.of(documentId, null))
            .setKey(AttributeKeyReserved.PUBLICATION.getKey()).updateValueType();

    Map<String, AttributeValue> attributes0 = r0.getAttributes(siteId);
    Map<String, AttributeValue> attributes1 = r1.getAttributes(siteId);

    Map<String, AttributeValue> keys0 = Map.of(PK, attributes0.get(PK), SK, attributes0.get(SK));
    Map<String, AttributeValue> keys1 = Map.of(PK, attributes1.get(PK), SK, attributes1.get(SK));

    return this.dbService.deleteItems(List.of(keys0, keys1));
  }

  private void deleteStorageObjectLock(final String siteId, final DocumentArtifact documentArtifact,
      final Collection<DocumentAttributeRecord> documentAttributes) {

    var hasRetentionMode = new DocumentAttributeHasRetentionMode(dbService);
    documentAttributes.forEach(a -> {
      var retentionMode = hasRetentionMode.apply(siteId, a);
      if (RetentionMode.GOVERNANCE.equals(retentionMode)) {
        documentStorage.deleteObjectLock(siteId, documentArtifact);
      }
    });
  }

  @Override
  public boolean exists(final String siteId, final DocumentArtifact document) {
    return new ExistsDocumentById().find(dbService, siteId, document);
  }

  @Override
  public boolean existsDocumentAttribute(final String siteId, final DocumentArtifact document,
      final String attributeKey) {
    List<DocumentAttributeRecord> documentAttribute =
        findDocumentAttribute(siteId, document, attributeKey, 1);
    return !documentAttribute.isEmpty();
  }

  /**
   * Get Record.
   *
   * @param pk {@link String}
   * @param sk {@link String}
   * @return {@link Optional} {@link Map} {@link AttributeValue}
   */
  private Optional<Map<String, AttributeValue>> find(final String pk, final String sk) {

    Map<String, AttributeValue> keyMap = keysGeneric(pk, sk);
    GetItemRequest r =
        GetItemRequest.builder().key(keyMap).tableName(this.documentTableName).build();

    Map<String, AttributeValue> result = this.dbClient.getItem(r).item();
    return result != null && !result.isEmpty() ? Optional.of(result) : Optional.empty();
  }

  /**
   * Get Records.
   *
   * @param pk {@link String}
   * @param sk {@link String}
   * @param indexName {@link String}
   * @param nextToken {@link String}
   * @param scanIndexForward {@link Boolean}
   * @param maxresults int
   * @return {@link Pagination} {@link DocumentFormat}
   */
  private Pagination<Map<String, AttributeValue>> find(final String pk, final String sk,
      final String indexName, final String nextToken, final Boolean scanIndexForward,
      final int maxresults) {

    Map<String, AttributeValue> startkey = new StringToMapAttributeValue().apply(nextToken);
    Map<String, AttributeValue> values = queryKeys(keysGeneric(pk, sk));

    String indexPrefix = indexName != null ? indexName : "";
    String expression = values.containsKey(":sk")
        ? indexPrefix + PK + " = :pk and begins_with(" + indexPrefix + SK + ", :sk)"
        : indexPrefix + PK + " = :pk";

    QueryRequest q = QueryRequest.builder().tableName(this.documentTableName).indexName(indexName)
        .keyConditionExpression(expression).expressionAttributeValues(values)
        .scanIndexForward(scanIndexForward).limit(maxresults).exclusiveStartKey(startkey).build();

    QueryResponse result = this.dbClient.query(q);
    return new Pagination<>(result.items(), result.lastEvaluatedKey());
  }

  /**
   * Find all a document's attributes.
   *
   * @param siteId {@link String}
   * @param document {@link DocumentArtifact}
   * @return {@link Collection} {@link DocumentAttributeRecord}
   */
  private Collection<DocumentAttributeRecord> findAllAttributes(final String siteId,
      final DocumentArtifact document) {

    final int limit = 1000;

    String nextToken = null;
    Collection<DocumentAttributeRecord> attributes = new ArrayList<>();

    Pagination<DocumentAttributeRecord> results;

    do {
      results = findDocumentAttributes(siteId, document, nextToken, limit);

      attributes.addAll(results.getResults());
      nextToken = results.getNextToken();

    } while (nextToken != null);

    return attributes;
  }

  /**
   * Get Record and transform to object.
   *
   * @param <T> Type of object
   * @param keys {@link Map} {@link AttributeValue}
   * @param nextToken {@link String}
   * @param maxresults int
   * @param func {@link Function}
   * @return {@link Optional} {@link Map} {@link AttributeValue}
   */
  private <T> Pagination<T> findAndTransform(final Map<String, AttributeValue> keys,
      final String nextToken, final int maxresults,
      final Function<Map<String, AttributeValue>, T> func) {
    return findAndTransform(PK, SK, keys, nextToken, maxresults, func);
  }

  /**
   * Get Record and transform to object.
   *
   * @param <T> Type of object
   * @param pkKey {@link String}
   * @param skKey {@link String}
   * @param keys {@link Map} {@link AttributeValue}
   * @param nextToken {@link String}
   * @param maxresults int
   * @param func {@link Function}
   * @return {@link Optional} {@link Map} {@link AttributeValue}
   */
  private <T> Pagination<T> findAndTransform(final String pkKey, final String skKey,
      final Map<String, AttributeValue> keys, final String nextToken, final int maxresults,
      final Function<Map<String, AttributeValue>, T> func) {
    String pk = keys.get(pkKey).s();
    String sk = keys.containsKey(skKey) ? keys.get(skKey).s() : null;
    String indexName = getIndexName(pkKey);

    Pagination<Map<String, AttributeValue>> results =
        find(pk, sk, indexName, nextToken, null, maxresults);

    List<T> list = results.getResults().stream().map(func).collect(Collectors.toList());

    return new Pagination<>(list, results.getNextToken());
  }

  private Map<String, List<DocumentArtifact>> findChildDocumentLinks(final String siteId,
      final Collection<String> parentIds) {
    if (parentIds.size() == 1) {
      String parentId = parentIds.iterator().next();
      return Map.of(parentId, findChildDocumentLinks(siteId, parentId));
    }

    int workers = Math.min(parentIds.size(), MAX_CONCURRENT_CHILD_QUERIES);
    try (var executor = Executors.newFixedThreadPool(workers)) {
      var lookups = parentIds.stream()
          .map(parentId -> CompletableFuture.supplyAsync(
              () -> Map.entry(parentId, findChildDocumentLinks(siteId, parentId)), executor))
          .toList();
      return lookups.stream().map(CompletableFuture::join)
          .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }
  }

  private List<DocumentArtifact> findChildDocumentLinks(final String siteId,
      final String parentId) {
    QueryRequest request = new GetChildDocumentsQuery(parentId).build(documentTableName, siteId,
        null, Integer.MAX_VALUE);
    return dbClient.queryPaginator(request).items().stream()
        .map(new AttributeValueToDocumentArtifact()).filter(java.util.Objects::nonNull).toList();
  }

  @Override
  public Map<String, List<DocumentRecord>> findChildDocuments(final String siteId,
      final Collection<String> parentIds) {
    if (parentIds.isEmpty()) {
      return Map.of();
    }

    Collection<String> distinctParentIds =
        parentIds instanceof Set<?> ? parentIds : new HashSet<>(parentIds);
    Map<String, List<DocumentArtifact>> links = findChildDocumentLinks(siteId, distinctParentIds);
    List<DocumentArtifact> children =
        links.values().stream().flatMap(Collection::stream).distinct().toList();
    if (children.isEmpty()) {
      return Map.of();
    }

    Map<String, DocumentRecord> records = findDocuments(siteId, children).stream()
        .collect(Collectors.toMap(DocumentRecord::documentId, Function.identity()));

    return links.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
        entry -> entry.getValue().stream().map(link -> records.get(link.documentId()))
            .filter(child -> child != null && entry.getKey().equals(child.belongsToDocumentId()))
            .toList()));
  }

  @Override
  public DocumentRecord findDocument(final String siteId, final DocumentArtifact document) {
    return new FindDocumentById().find(dbService, dbService.getTableName(), siteId, document);
  }

  @Override
  public Pagination<DocumentRecordSet> findDocument(final String siteId,
      final DocumentArtifact document, final boolean includeChildDocuments, final String nextToken,
      final int limit) {

    DocumentRecordSet drs = null;
    Map<String, AttributeValue> lastEvaluatedKey = null;

    DocumentRecord record = findDocument(siteId, document);

    if (record != null) {

      Collection<DocumentRecordSet> childs = null;

      if (includeChildDocuments) {

        var childDocuments = new GetChildDocumentsQuery(document.documentId()).query(dbService,
            siteId, nextToken, limit);

        var childDocumentIds =
            childDocuments.items().stream().map(new AttributeValueToDocumentArtifact()).toList();

        List<DocumentRecord> childDocs = findDocuments(siteId, childDocumentIds);
        childs = childDocs.stream().map(a -> new DocumentRecordSet(a, null, null, null)).toList();
        // item.setDocuments(childDocs);

        lastEvaluatedKey = childDocuments.lastEvaluatedKey();
      }

      drs = new DocumentRecordSet(record, null, null, childs);
    }

    return new Pagination<>(drs != null ? List.of(drs) : null, lastEvaluatedKey);
  }

  @Override
  public List<DocumentAttributeRecord> findDocumentAttribute(final String siteId,
      final DocumentArtifact document, final String attributeKey) {
    final int limit = 100;
    return findDocumentAttribute(siteId, document, attributeKey, limit);
  }

  private List<DocumentAttributeRecord> findDocumentAttribute(final String siteId,
      final DocumentArtifact document, final String attributeKey, final int limit) {

    DocumentAttributeRecord r = new DocumentAttributeRecord().setDocument(document)
        .setKey(attributeKey).setValueType(DocumentAttributeValueType.KEY_ONLY);
    String sk = r.buildKey(siteId).sk();

    QueryConfig config = new QueryConfig().scanIndexForward(Boolean.TRUE);

    QueryResponse response =
        this.dbService.queryBeginsWith(config, r.fromS(r.pk(siteId)), r.fromS(sk), null, limit);

    return response.items().stream()
        .map(a -> new DocumentAttributeRecord().getFromAttributes(siteId, a)).toList();
  }

  @Override
  public Pagination<DocumentAttributeRecord> findDocumentAttributes(final String siteId,
      final DocumentArtifact document, final String nextToken, final int limit) {

    DocumentAttributeRecord r = new DocumentAttributeRecord().setDocument(document).setKey("")
        .setStringValue("").updateValueType();
    DynamoDbKey key = r.buildKey(siteId);
    String sk = key.skSubstring(document.artifactId() != null ? 2 : 1) + "#";
    Map<String, AttributeValue> startkey = new StringToMapAttributeValue().apply(nextToken);

    QueryConfig config = new QueryConfig().scanIndexForward(Boolean.TRUE);
    QueryResponse response = this.dbService.queryBeginsWith(config, r.fromS(r.pk(siteId)),
        fromS(sk)/* r.fromS(AttributeRecord.ATTR) */, startkey, limit);

    List<DocumentAttributeRecord> list = response.items().stream()
        .map(a -> new DocumentAttributeRecord().getFromAttributes(siteId, a)).toList();

    return new Pagination<>(list, response.lastEvaluatedKey());
  }

  @Override
  public Pagination<DocumentAttributeRecord> findDocumentAttributesByType(final String siteId,
      final DocumentArtifact document, final DocumentAttributeValueType valueType,
      final String nextToken, final int limit) {

    DocumentAttributeRecord r =
        new DocumentAttributeRecord().setDocument(document).setValueType(valueType);
    Map<String, AttributeValue> startkey = new StringToMapAttributeValue().apply(nextToken);

    QueryConfig config = new QueryConfig().scanIndexForward(Boolean.TRUE).indexName(GSI2);
    QueryResponse response = this.dbService.queryBeginsWith(config, r.fromS(r.pkGsi2(siteId)),
        r.fromS(ATTR + valueType), startkey, limit);

    List<Map<String, AttributeValue>> batch =
        this.dbService.getBatch(new BatchGetConfig(), response.items());

    List<DocumentAttributeRecord> list = batch.stream()
        .map(a -> new DocumentAttributeRecord().getFromAttributes(siteId, a)).toList();

    return new Pagination<>(list, response.lastEvaluatedKey());
  }

  @Override
  public List<DocumentRecord> findDocuments(final String siteId,
      final List<DocumentArtifact> documents) {

    List<DocumentRecord> results = Collections.emptyList();

    BatchGetConfig config = new BatchGetConfig();

    if (!documents.isEmpty()) {

      List<Map<String, AttributeValue>> keys =
          documents.stream().map(doc -> new DocumentRecordBuilder().document(doc).buildKey(siteId))
              .map(DynamoDbKey::toMap).toList();

      Collection<List<Map<String, AttributeValue>>> values = getBatch(config, keys).values();
      List<Map<String, AttributeValue>> result =
          !values.isEmpty() ? values.iterator().next() : Collections.emptyList();

      List<DocumentRecord> items = result.stream().map(DocumentRecord::fromAttributeMap).toList();

      items = sortByIds(documents, items);

      if (!items.isEmpty()) {
        results = items;
      }
    }

    return results;
  }

  @Override
  public Pagination<DocumentRecord> findDocumentsByDate(final String siteId,
      final ZonedDateTime date, final String token, final int maxresults) {

    List<Map<String, String>> searchMap = generateSearchCriteria(siteId, date, token);

    Pagination<DocumentRecord> results =
        findDocumentsBySearchMap(siteId, searchMap, token, maxresults);

    // if number of results == maxresult, check to see if next page has at least 1 record.
    if (results.getResults().size() == maxresults) {
      String nextToken = results.getNextToken();
      searchMap = generateSearchCriteria(siteId, date, nextToken);
      Pagination<DocumentRecord> next = findDocumentsBySearchMap(siteId, searchMap, nextToken, 1);

      if (next.getResults().isEmpty()) {
        results = new Pagination<>(results.getResults());
      }
    }

    return results;
  }

  /**
   * Find Documents using the Search Map.
   *
   * @param siteId DynamoDB PK siteId
   * @param searchMap {@link List}
   * @param nextToken {@link String}
   * @param maxresults int
   * @return {@link Pagination}
   */
  private Pagination<DocumentRecord> findDocumentsBySearchMap(final String siteId,
      final List<Map<String, String>> searchMap, final String nextToken, final int maxresults) {

    int max = maxresults;
    String itemsToken = null;
    String qtoken = nextToken;
    List<DocumentRecord> items = new ArrayList<>();

    for (Map<String, String> map : searchMap) {
      String pk = map.get("pk");
      String skMin = map.get("skMin");
      String skMax = map.get("skMax");
      Pagination<DocumentRecord> results = queryDocuments(siteId, pk, skMin, skMax, qtoken, max);

      items.addAll(results.getResults());
      itemsToken = results.getNextToken();
      max = max - results.getResults().size();

      if (max < 1) {
        break;
      }

      qtoken = null;
    }

    return new Pagination<>(items, itemsToken);
  }

  @Override
  public Map<String, Collection<DocumentTag>> findDocumentsTags(final String siteId,
      final Collection<String> documentIds, final List<String> tags) {

    final Map<String, Collection<DocumentTag>> tagMap = new HashMap<>();
    List<Map<String, AttributeValue>> keys = new ArrayList<>();

    documentIds.forEach(id -> {
      tagMap.put(id, new ArrayList<>());
      tags.forEach(tag -> {
        Map<String, AttributeValue> key = keysDocumentTag(siteId, id, tag);
        keys.add(key);
      });
    });

    List<List<Map<String, AttributeValue>>> paritions = Objects.parition(keys, MAX_QUERY_RECORDS);

    for (List<Map<String, AttributeValue>> partition : paritions) {

      Map<String, KeysAndAttributes> requestedItems =
          Map.of(this.documentTableName, KeysAndAttributes.builder().keys(partition).build());

      BatchGetItemRequest batchReq =
          BatchGetItemRequest.builder().requestItems(requestedItems).build();
      BatchGetItemResponse batchResponse = this.dbClient.batchGetItem(batchReq);

      Collection<List<Map<String, AttributeValue>>> values = batchResponse.responses().values();
      List<Map<String, AttributeValue>> result =
          !values.isEmpty() ? values.iterator().next() : Collections.emptyList();

      AttributeValueToDocumentTag toDocumentTag = new AttributeValueToDocumentTag(siteId);
      List<DocumentTag> list = result.stream().map(toDocumentTag).toList();

      for (DocumentTag tag : list) {
        tagMap.get(tag.getDocumentId()).add(tag);
      }
    }

    return tagMap;
  }

  @Override
  public DocumentTag findDocumentTag(final String siteId, final DocumentArtifact document,
      final String tagKey) {

    DocumentTag item = null;
    QueryResponse response = findDocumentTagAttributes(siteId, document, tagKey, 1);
    List<Map<String, AttributeValue>> items = response.items();

    if (!items.isEmpty()) {
      item = new AttributeValueToDocumentTag(siteId).apply(items.getFirst());
    }

    return item;
  }

  /**
   * Find Document Tag {@link AttributeValue}.
   *
   * @param siteId DynamoDB PK siteId
   * @param document {@link DocumentArtifact}
   * @param tagKey {@link String}
   * @param maxresults {@link Integer}
   *
   * @return {@link QueryResponse}
   */
  private QueryResponse findDocumentTagAttributes(final String siteId,
      final DocumentArtifact document, final String tagKey, final Integer maxresults) {

    var key = new DocumentTagRecordBuilder().document(document).tagKey(tagKey).buildKey(siteId);

    QueryRequest q = DynamoDbQueryBuilder.builder().pk(key.pk()).scanIndexForward(true)
        .beginsWith(key.sk()).limit(maxresults).build(this.documentTableName);

    return this.dbClient.query(q);
  }

  @Override
  public Pagination<DocumentTag> findDocumentTags(final String siteId,
      final DocumentArtifact document, final String nextToken, final int limit) {

    var key = new DocumentTagRecordBuilder().document(document).tagKey("").buildKey(siteId);

    int count = document.artifactId() != null ? 2 : 1;
    String sk = key.skSubstring(count) + "#";
    Map<String, AttributeValue> keys = Map.of(PK, fromS(key.pk()), SK, fromS(sk));

    Pagination<DocumentTag> tags =
        findAndTransform(keys, nextToken, limit, new AttributeValueToDocumentTag(siteId));

    // filter duplicates
    DocumentTag prev = null;
    for (Iterator<DocumentTag> itr = tags.getResults().iterator(); itr.hasNext();) {
      DocumentTag t = itr.next();
      if (prev != null && prev.getKey().equals(t.getKey())) {
        itr.remove();
      } else {
        prev = t;
      }
    }

    return tags;
  }

  @Override
  public ZonedDateTime findMostDocumentDate() {
    ZonedDateTime date = null;
    Pagination<Map<String, AttributeValue>> result =
        find(PREFIX_DOCUMENT_DATE, null, null, null, Boolean.FALSE, 1);

    if (!result.getResults().isEmpty()) {
      String dateString = result.getResults().getFirst().get(SK).s();
      date = DateUtil.toDateTimeFromString(dateString, null);
    }

    return date;
  }

  @Override
  public Optional<Preset> findPreset(final String siteId, final String id) {
    Map<String, AttributeValue> keyMap = keysPreset(siteId, id);
    Optional<Map<String, AttributeValue>> result = find(keyMap.get("PK").s(), keyMap.get("SK").s());

    AttributeValueToPreset format = new AttributeValueToPreset();
    return result.map(format);
  }

  @Override
  public Pagination<Preset> findPresets(final String siteId, final String id, final String type,
      final String name, final String nextToken, final int maxresults) {
    Map<String, AttributeValue> keys = keysPresetGsi2(siteId, id, type, name);
    return findAndTransform(GSI2_PK, GSI2_SK, keys, nextToken, maxresults,
        new AttributeValueToPreset());
  }

  @Override
  public Optional<PresetTag> findPresetTag(final String siteId, final String id,
      final String tagKey) {
    Map<String, AttributeValue> keyMap = keysPresetTag(siteId, id, tagKey);
    Optional<Map<String, AttributeValue>> result = find(keyMap.get("PK").s(), keyMap.get("SK").s());

    AttributeValueToPresetTag format = new AttributeValueToPresetTag();
    return result.map(format);
  }

  @Override
  public Pagination<PresetTag> findPresetTags(final String siteId, final String id,
      final String nextToken, final int maxresults) {
    Map<String, AttributeValue> keys = keysPresetTag(siteId, id, null);
    return findAndTransform(keys, nextToken, maxresults, new AttributeValueToPresetTag());
  }

  @Override
  public DocumentPublicationRecord findPublishDocument(final String siteId,
      final String documentId) {
    DocumentPublicationRecord r = new DocumentPublicationRecord().setDocumentId(documentId);
    Map<String, AttributeValue> a = this.dbService.get(r.fromS(r.pk(siteId)), r.fromS(r.sk()));

    if (!a.isEmpty()) {
      r = r.getFromAttributes(siteId, a);
    } else {
      r = null;
    }

    return r;
  }

  @Override
  public Pagination<DocumentRecord> findSoftDeletedDocuments(final String siteId, final Date start,
      final Date end, final String sort, final String nextToken, final int limit) {

    boolean scanForward = "ASC".equalsIgnoreCase(sort);
    GetSoftDeletedDocumentsQuery softDeletedQuery =
        new GetSoftDeletedDocumentsQuery(start, end, scanForward);
    QueryRequest query = shouldQueryLegacySoftDeletedDocuments(start, end, nextToken)
        ? softDeletedQuery.buildPrimaryKey(this.documentTableName, siteId, nextToken, limit)
        : softDeletedQuery.build(this.documentTableName, siteId, nextToken, limit);
    QueryResponse response = this.dbService.query(query, false);

    if (shouldFallbackToLegacySoftDeletedDocuments(start, end, nextToken, response)) {
      query = softDeletedQuery.buildPrimaryKey(this.documentTableName, siteId, nextToken, limit);
      response = this.dbService.query(query, false);
    }

    var keys = response.items().stream().map(DynamoDbKey::fromAttributeMap).toList();
    List<DocumentRecord> documents = this.dbService.getBatchByKey(new BatchGetConfig(), keys)
        .stream().map(DocumentRecord::fromAttributeMap).toList();
    return new Pagination<>(documents, response.lastEvaluatedKey());
  }

  private Collection<DocumentAttributeRecord> generateDocumentAttributesToSave(final String siteId,
      final DocumentArtifact document, final DocumentAttributeRecordListBuilder listBuilder,
      final AttributeValidationType validation, final AttributeAccessApproval accessApproval)
      throws ValidationException {

    Collection<DocumentAttributeRecord> newDocumentAttributeRecords =
        listBuilder.getNewAttributes();
    Collection<DocumentAttributeRecord> previousDocumentAttributeRecords =
        listBuilder.getPreviousAttributes();
    Collection<DocumentAttributeRecord> attributesToBeDeleted =
        listBuilder.getToBeDeletedAttributes();
    Collection<DocumentAttributeRecord> previousCompositeKeys =
        listBuilder.getPreviousCompositeKeys();

    // Previous document attributes without the ones that are going to be removed, so we don't
    // generate composite keys for them
    List<DocumentAttributeRecord> previousDocumentAttributes = previousDocumentAttributeRecords
        .stream().filter(element -> !attributesToBeDeleted.contains(element)).toList();

    Collection<DocumentAttributeRecord> allAttributes =
        Objects.concat(newDocumentAttributeRecords, previousDocumentAttributes);

    Set<String> attrkeys =
        allAttributes.stream().map(DocumentAttributeRecord::getKey).collect(Collectors.toSet());

    List<SchemaAttributes> schemaAttributes =
        new DocumentAttributeRecordsToSchemaAttributes(schemaService, siteId).apply(allAttributes);

    // generate DocumentAttributeRecord with default values.
    Collection<DocumentAttributeRecord> defaultValues =
        new SchemaRequiredDefaultValueKeyGenerator(this.attributeService).apply(schemaAttributes,
            siteId, document, attrkeys);

    newDocumentAttributeRecords = concat(newDocumentAttributeRecords, defaultValues);
    allAttributes = concat(allAttributes, defaultValues);

    AttributeAccessApproval resolvedAccessApproval =
        resolveAccessApproval(accessApproval, allAttributes);

    Collection<DocumentAttributeRecord> newCompositeKeys =
        new SchemaCompositeKeyGenerator().apply(schemaAttributes, document, allAttributes);

    Collection<DocumentAttributeRecord> compositeKeysToBeDeleted = previousCompositeKeys.stream()
        .filter(Predicate.not(new DocumentAttributeKeyPredicate(newCompositeKeys))).toList();

    Collection<DocumentAttributeRecord> documentAttributes =
        Objects.concat(newDocumentAttributeRecords, newCompositeKeys);

    // validation
    validateDocumentAttributes(schemaAttributes, siteId, document, documentAttributes,
        attributesToBeDeleted, previousDocumentAttributes,
        new AttributeValidation(validation, resolvedAccessApproval));

    listBuilder.setCompositeKeysToBeDeleted(compositeKeysToBeDeleted);

    return documentAttributes;
  }

  /**
   * Generate DynamoDB PK(s)/SK(s) to search.
   *
   * @param siteId DynamoDB PK siteId
   * @param date {@link ZonedDateTime}
   * @param nextToken {@link String}
   * @return {@link List} {@link String}
   */
  private List<Map<String, String>> generateSearchCriteria(final String siteId,
      final ZonedDateTime date, final String nextToken) {

    List<Map<String, String>> list = new ArrayList<>();

    LocalDateTime startDate = LocalDateTime.ofInstant(date.toInstant(), ZoneOffset.UTC);
    LocalDateTime endDate = startDate.plusDays(1);

    Map<String, AttributeValue> startkey = new StringToMapAttributeValue().apply(nextToken);

    String pk1 = PREFIX_DOCUMENT_DATE_TS + startDate.format(this.yyyymmddFormatter);
    String pk2 = PREFIX_DOCUMENT_DATE_TS + endDate.format(this.yyyymmddFormatter);
    boolean nextDayPagination = isNextDayPagination(siteId, pk1, startkey);

    if (!nextDayPagination) {
      String skMin = startkey != null ? startkey.get(GSI1_SK).s()
          : this.df.format(Date.from(startDate.toInstant(ZoneOffset.UTC)));
      Map<String, String> map = createSearchMap(siteId, pk1, skMin, null);
      list.add(map);
    }

    if (!pk1.equals(pk2)) {
      String skMin =
          this.df.format(Date.from(endDate.toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC)));
      String skMax = this.df.format(Date.from(endDate.toInstant(ZoneOffset.UTC)));

      if (startkey != null && nextDayPagination) {
        Map<String, String> map = createSearchMap(siteId, pk2, startkey.get(GSI1_SK).s(), skMax);
        list.add(map);
      } else if (!skMin.equals(skMax)) {
        Map<String, String> map = createSearchMap(siteId, pk2, skMin, skMax);
        list.add(map);
      }
    }

    list.forEach(m -> m.put("pk", resetDatabaseKey(siteId, m.get("pk"))));

    return list;
  }

  private AttributeDataType getAttributeDataType(final String siteId, final String attributeKey) {
    AttributeKeyReserved reserved = AttributeKeyReserved.find(attributeKey);
    if (reserved != null) {
      return reserved.getDataType();
    }

    AttributeRecord attribute = this.attributeService.getAttribute(siteId, attributeKey);
    return attribute != null ? attribute.getDataType() : null;
  }

  /**
   * Find the attributes which need to be deleted based on the
   * operation/{@link AttributeValidationAccess}.
   * 
   * @param validationAccess {@link AttributeValidationAccess}
   * @param attributes {@link Collection} {@link DocumentAttributeRecord}
   * @param previousAttributes {@link Collection} {@link DocumentAttributeRecord}
   * @return {@link Collection} {@link DocumentAttributeRecord}
   */
  private Collection<DocumentAttributeRecord> getAttributesToBeDeleted(
      final AttributeValidationAccess validationAccess,
      final Collection<DocumentAttributeRecord> attributes,
      final Collection<DocumentAttributeRecord> previousAttributes) {

    Collection<DocumentAttributeRecord> attributesToBeDeleted = Collections.emptyList();

    // when updating attributes remove previous matching keys
    if (AttributeValidationAccess.ADMIN_UPDATE.equals(validationAccess)
        || AttributeValidationAccess.UPDATE.equals(validationAccess)) {

      Set<String> attributeKeys =
          attributes.stream().map(DocumentAttributeRecord::getKey).collect(Collectors.toSet());
      Set<String> keys = createAttributeKeys(attributes);

      attributesToBeDeleted =
          previousAttributes.stream().filter(Predicate.not(PREDICIATE_COMPOSITE_KEY))
              .filter(a -> isDocumentAttributeKeyMatchPredicate(a, attributeKeys, keys)).toList();
    } else if (isSetAccess(validationAccess)) {
      // when setting attributes remove existing attribute keys
      attributesToBeDeleted = previousAttributes;

    } else if (isSetItemAccess(validationAccess)) { // remove all keys associated with the attribute
      Set<String> attributeKeys =
          attributes.stream().map(DocumentAttributeRecord::getKey).collect(Collectors.toSet());
      attributesToBeDeleted =
          previousAttributes.stream().filter(a -> attributeKeys.contains(a.getKey())).toList();
    }

    return attributesToBeDeleted;
  }

  private Date getAttributeValueAsDate(final String attributeKey, final String attributeValue) {
    try {
      return DateUtil.toDateFromString(attributeValue, ZoneOffset.UTC);
    } catch (DateTimeException e) {
      throw ValidationException.builder().error(attributeKey, "invalid date value").build();
    }
  }

  /**
   * Get Batch Keys.
   *
   * @param keys {@link List} {@link Map} {@link AttributeValue}
   * @param config {@link BatchGetConfig}
   * @return {@link Map}
   */
  private Map<String, List<Map<String, AttributeValue>>> getBatch(final BatchGetConfig config,
      final Collection<Map<String, AttributeValue>> keys) {
    ReadRequestBuilder builder = new ReadRequestBuilder();
    builder.append(this.documentTableName, keys);
    return builder.batchReadItems(this.dbClient, config);
  }

  private String getChildTimeToLive(final DocumentRecordSet childDoc,
      final SaveDocumentOptions options) {
    String childTimeToLive = childDoc.documentRecord().timeToLive();
    return childTimeToLive != null ? childTimeToLive : options.timeToLive();
  }

  private Collection<DocumentAttributeRecord> getCompositeKeysToBeDeletedByAttributes(
      final DocumentAttributeRecordListBuilder listBuilder) {

    Set<String> keys = listBuilder.getToBeDeletedAttributes().stream()
        .map(DocumentAttributeRecord::getKey).collect(Collectors.toSet());

    return listBuilder.getPreviousCompositeKeys().stream().filter(c -> {
      String[] ss = c.getKey().split(DbKeys.COMPOSITE_KEY_DELIM);
      return Arrays.stream(ss).anyMatch(keys::contains);
    }).toList();
  }

  private Map<String, AttributeValue> getDocumentAttributeValueData(
      final DocumentAttributeRecord attribute) {
    Map<String, AttributeValue> values = attribute.getDataAttributes();
    values.keySet().removeAll(Set.of("inserteddate", "lastModifiedDate", "userId"));
    return values;
  }

  private EntityRecord getEntityRecord(final String siteId, final DocumentAttributeRecord dar) {
    var entityKeyValue = DocumentAttributeEntityKeyValue.fromString(dar.getStringValue());
    return new FindEntityById().find(dbService, siteId, entityKeyValue);
  }

  private DynamodbRecordTx getSaveDocumentAttributesTx(final String siteId,
      final DocumentArtifact document, final DocumentRecord item,
      final Collection<DocumentAttributeRecord> newAttributes,
      final AttributeValidationType validation, final AttributeAccessApproval accessApproval)
      throws ValidationException {

    DynamodbRecordTx tx;

    if (newAttributes != null) {

      AttributeAccessApproval effectiveAccessApproval = accessApproval != null ? accessApproval
          : new AttributeAccessApproval(AttributeValidationAccess.NONE);
      DocumentAttributeRecordListBuilder listBuilder = createAttributeListBuilder(siteId, document,
          item, newAttributes, effectiveAccessApproval.defaultAccess());

      Collection<DocumentAttributeRecord> compositeKeysToBeDeleted =
          getCompositeKeysToBeDeletedByAttributes(listBuilder);

      // generate Document Attributes To Save
      Collection<DocumentAttributeRecord> toSave = generateDocumentAttributesToSave(siteId,
          document, listBuilder, validation, effectiveAccessApproval);

      compositeKeysToBeDeleted =
          Objects.concat(compositeKeysToBeDeleted, listBuilder.getCompositeKeysToBeDeleted());

      updateDocumentAttributeTimestamps(toSave, listBuilder.getPreviousAllAttributes());

      Collection<DocumentAttributeRecord> toBeDeleted =
          concat(listBuilder.getToBeDeletedAttributes(), compositeKeysToBeDeleted).stream()
              .filter(Predicate.not(new DynamodbRecordKeyPredicate(toSave))).toList();

      if (!toBeDeleted.isEmpty() && toSave.isEmpty()) {
        throw new ValidationException(List.of(new ValidationErrorImpl()
            .error("No attributes found to be saved, only found ones to delete")));
      }

      tx = new DynamodbRecordTx(toSave, toBeDeleted, listBuilder.getPreviousAllAttributes());

    } else {
      tx = new DynamodbRecordTx(Collections.emptyList(), Collections.emptyList(),
          Collections.emptyList());
    }

    return tx;
  }

  /**
   * Generate Save Tags DynamoDb Keys.
   *
   * @param siteId {@link String}
   * @param document {@link DocumentArtifact}
   * @param tags {@link Collection} {@link DocumentTagRecord}
   * @return {@link List} {@link Map}
   */
  private List<Map<String, AttributeValue>> getSaveTagsAttributes(final String siteId,
      final DocumentArtifact document, final Collection<DocumentTagRecord> tags) {

    Predicate<DocumentTagRecord> predicate = tag -> DocumentTagType.SYSTEMDEFINED.equals(tag.type())
        || !SYSTEM_DEFINED_TAGS.contains(tag.tagKey());

    List<DocumentTagRecord> tagRecords = new ArrayList<>();
    notNull(tags).stream().filter(predicate).forEach(tag -> {
      DocumentTagRecordBuilder builder = new DocumentTagRecordBuilder();
      List<DocumentTagRecord> r = builder.tag(tag).document(document).build(siteId);
      tagRecords.addAll(r);
    });

    return tagRecords.stream().map(DocumentTagRecord::getAttributes).toList();
  }

  private Schema getSchame(final String siteId) {
    return this.schemaService.getSitesSchema(siteId);
  }

  private boolean hasArtifactDocuments(final String siteId, final String documentId) {
    QueryResult response = new GetDocumentArtifactsQuery(documentId).query(dbService,
        dbService.getTableName(), siteId, null, 1);
    return !response.items().isEmpty();
  }

  private boolean hasSoftDeletedArtifactDocuments(final String siteId, final String documentId,
      final String hardDeletedArtifactId) {

    var softDeletedArtifacts =
        new DeleteSoftDeletedDocumentArtifactsQuery(DocumentArtifact.of(documentId, null));

    QueryResult response =
        softDeletedArtifacts.query(dbService, dbService.getTableName(), siteId, null, 2);

    return response.items().stream().map(i -> DynamoDbTypes.toString(i.get("artifactId")))
        .anyMatch(artifactId -> !hardDeletedArtifactId.equals(artifactId));
  }

  private boolean isDocumentAttributeKeyMatchPredicate(final DocumentAttributeRecord a,
      final Set<String> attributeKeys, final Set<String> keys) {
    return attributeKeys.contains(a.getKey()) && !keys.contains(a.pk(null) + "#" + a.sk());
  }

  @Override
  public boolean isFolderExists(final String siteId, final String path) {

    boolean exists = false;
    try {
      Map<String, Object> map = this.folderIndexProcessor.getIndex(siteId, path);

      if ("folder".equals(map.get("type"))) {
        GetItemResponse response =
            this.dbClient.getItem(GetItemRequest.builder().tableName(this.documentTableName)
                .key(Map.of(PK, AttributeValue.builder().s((String) map.get(PK)).build(), SK,
                    AttributeValue.builder().s((String) map.get(SK)).build()))
                .build());
        exists = !response.item().isEmpty();
      }
    } catch (IOException e) {
      // ignore
    }

    return exists;
  }

  /**
   * Checks the {@link Map} of {@link AttributeValue} if the PK in the map matches DateKey. If they
   * do NOT match and map is NOT null. Then we are pagination on the NEXT Day.
   *
   * @param siteId DynamoDB PK siteId
   * @param dateKey (yyyy-MM-dd) format
   * @param map {@link Map}
   * @return boolean
   */
  private boolean isNextDayPagination(final String siteId, final String dateKey,
      final Map<String, AttributeValue> map) {
    return map != null && !dateKey.equals(resetDatabaseKey(siteId, map.get(GSI1_PK).s()));
  }

  private boolean isPathChanged(final DocumentRecord document, final DocumentRecord previous) {
    return previous == null || !document.path().equals(previous.path());
  }

  private boolean isSetAccess(final AttributeValidationAccess validationAccess) {
    return AttributeValidationAccess.ADMIN_SET.equals(validationAccess)
        || AttributeValidationAccess.SET.equals(validationAccess);
  }

  private boolean isSetItemAccess(final AttributeValidationAccess validationAccess) {
    return AttributeValidationAccess.ADMIN_SET_ITEM.equals(validationAccess)
        || AttributeValidationAccess.SET_ITEM.equals(validationAccess);
  }

  /**
   * Post Processing Document Attribute Validation Errors. If updating and attribute key is missing
   * error, check to see if the attribute was added previously.
   *
   * @param siteId {@link String}
   * @param document {@link DocumentArtifact}
   * @param validationAccess {@link AttributeValidationAccess}
   * @param errors {@link Collection} {@link ValidationError}
   */
  private void postValidateDocumentAttributeErrors(final String siteId,
      final DocumentArtifact document, final AttributeValidationAccess validationAccess,
      final Collection<ValidationError> errors) {

    if (AttributeValidationAccess.ADMIN_UPDATE.equals(validationAccess)
        || AttributeValidationAccess.UPDATE.equals(validationAccess)) {

      List<ValidationError> missingRequiredErrors =
          errors.stream().filter(e -> e.error().startsWith("missing required attribute")).toList();
      for (ValidationError error : missingRequiredErrors) {

        String attributeKey = error.key();

        List<DocumentAttributeRecord> documentAttribute =
            findDocumentAttribute(siteId, document, attributeKey, 1);

        if (!documentAttribute.isEmpty()) {
          errors.remove(error);
        }
      }
    }
  }

  private void processDeleteDocumentAudit(final String siteId, final DocumentArtifact document,
      final boolean softDelete, final DeleteResults deleted) {
    if (this.interceptor != null) {

      Collection<Map<String, AttributeValue>> list = deleted.attributes();
      Map<String, AttributeValue> documentRecord = list.stream().filter(
          l -> "document".equals(l.get(SK).s()) || l.get(SK).s().startsWith("softdelete#document#"))
          .findAny().orElse(null);

      if (documentRecord != null) {
        AttributeValueToMap toMap = new AttributeValueToMap();

        list.forEach(a -> {
          if (a.containsKey("SK") && a.get("SK").s().startsWith("attr#")) {
            this.interceptor.deleteDocumentAttribute(siteId, document, softDelete, toMap.apply(a));
          }
        });

        this.interceptor.deleteDocument(siteId, document, softDelete, toMap.apply(documentRecord));
      }
    }
  }

  @Override
  public void publishDocument(final String siteId, final String documentId, final String s3version,
      final String path, final String contentType, final String userId) {

    DocumentPublicationRecord val =
        new DocumentPublicationRecord().setPath(path).setS3version(s3version)
            .setContentType(contentType).setDocumentId(documentId).setUserId(userId);

    DocumentAttributeRecord r =
        new DocumentAttributeRecord().setDocument(DocumentArtifact.of(documentId, null))
            .setKey(AttributeKeyReserved.PUBLICATION.getKey()).setUserId(userId)
            .setStringValue(documentId).setInsertedDate(new Date())
            .setValueType(DocumentAttributeValueType.PUBLICATION);

    this.dbService.putItems(List.of(r.getAttributes(siteId), val.getAttributes(siteId)));

    AttributeRecord a = new AttributeRecord().documentId(AttributeKeyReserved.PUBLICATION.getKey())
        .key(AttributeKeyReserved.PUBLICATION.getKey()).type(AttributeType.STANDARD)
        .dataType(AttributeDataType.PUBLICATION);

    if (!this.dbService.exists(a.fromS(a.pk(siteId)), a.fromS(a.sk()))) {
      this.dbService.putItem(a.getAttributes(siteId));
    }
  }

  /**
   * Query Documents by Primary Key.
   *
   * @param siteId DynamoDB PK siteId
   * @param pk {@link String}
   * @param skMin {@link String}
   * @param skMax {@link String}
   * @param nextToken {@link String}
   * @param maxresults int
   * @return {@link Pagination}
   */
  private Pagination<DocumentRecord> queryDocuments(final String siteId, final String pk,
      final String skMin, final String skMax, final String nextToken, final int maxresults) {

    String expr = GSI1_PK + " = :pk";
    Map<String, AttributeValue> values = new HashMap<>();
    values.put(":pk", AttributeValue.builder().s(createDatabaseKey(siteId, pk)).build());

    Map<String, AttributeValue> startkey = new StringToMapAttributeValue().apply(nextToken);

    if (skMax != null) {
      values.put(":sk1", AttributeValue.builder().s(skMin).build());
      values.put(":sk2", AttributeValue.builder().s(skMax).build());
      expr += " and " + GSI1_SK + " between :sk1 and :sk2";
    } else if (skMin != null) {
      values.put(":sk", AttributeValue.builder().s(skMin).build());
      expr += " and " + GSI1_SK + " >= :sk";
    }

    QueryRequest q = QueryRequest.builder().tableName(this.documentTableName).indexName(GSI1)
        .keyConditionExpression(expr).expressionAttributeValues(values).limit(maxresults)
        .exclusiveStartKey(startkey).build();

    QueryResponse result = this.dbClient.query(q);
    var documentRecords = result.items().stream().map(DocumentRecord::fromAttributeMap).toList();

    if (!documentRecords.isEmpty()) {
      var documents = documentRecords.stream().map(DocumentRecord::document).toList();
      documentRecords = findDocuments(siteId, documents);
    }

    return new Pagination<>(documentRecords, result.lastEvaluatedKey());
  }

  @Override
  public void reindexDocumentAttributes(final String siteId, final DocumentArtifact document)
      throws ValidationException {
    saveDocumentAttributes(siteId, document, Collections.emptyList(), AttributeValidationType.NONE,
        AttributeValidationAccess.ADMIN_UPDATE);
  }

  private void removePreviousPath(final String siteId, final DocumentRecord previous,
      final WriteRequestOperations writeOperations) {
    if (previous != null) {
      List<FolderIndexRecord> folderIndexRecords =
          new PathToFolderIndexRecords(dbService).apply(siteId, previous.path());
      FolderIndexRecord fileRecord = last(folderIndexRecords);
      if (fileRecord != null) {
        var key = fileRecord.buildKey(siteId).key();
        if (!writeOperations.transactionExists(key)) {
          writeOperations.appendTransactionDelete(this.documentTableName, key);
        }
      }
    }
  }

  @Override
  public boolean removeTag(final String siteId, final DocumentArtifact document,
      final String tagKey, final String tagValue) {

    QueryResponse response = findDocumentTagAttributes(siteId, document, tagKey, null);
    List<Map<String, AttributeValue>> items = response.items();

    List<DeleteItemRequest> deletes = new ArrayList<>();
    List<PutItemRequest> puts = new ArrayList<>();

    items.forEach(i -> {

      String pk = i.get("PK").s();
      String sk = i.get("SK").s();
      String value = i.get("tagValue").s();
      Map<String, AttributeValue> key = keysGeneric(pk, sk);

      if (value.equals(tagValue)) {
        DeleteItemRequest deleteItemRequest =
            DeleteItemRequest.builder().tableName(this.documentTableName).key(key).build();
        deletes.add(deleteItemRequest);

      } else if (i.containsKey("tagValues")) {

        List<AttributeValue> avalues = i.get("tagValues").l();
        avalues =
            avalues.stream().filter(v -> !v.s().equals(tagValue)).collect(Collectors.toList());

        Map<String, AttributeValue> m = new HashMap<>(i);
        if (avalues.size() == 1) {
          m.remove("tagValues");
          m.put("tagValue", avalues.getFirst());
        } else {
          m.put("tagValues", AttributeValue.builder().l(avalues).build());
        }
        puts.add(PutItemRequest.builder().tableName(this.documentTableName).item(m).build());
      }
    });

    deletes.forEach(this.dbClient::deleteItem);
    puts.forEach(this.dbClient::putItem);

    return !deletes.isEmpty();
  }

  @Override
  public void removeTags(final String siteId, final DocumentArtifact document,
      final Collection<String> tags) {

    for (String tag : tags) {

      QueryResponse response = findDocumentTagAttributes(siteId, document, tag, null);

      List<Map<String, AttributeValue>> items = response.items();
      items = items.stream().filter(i -> tag.equals(i.get("tagKey").s())).toList();

      items.forEach(i -> {
        Map<String, AttributeValue> key = keysGeneric(i.get("PK").s(), i.get("SK").s());
        DeleteItemRequest deleteItemRequest =
            DeleteItemRequest.builder().tableName(this.documentTableName).key(key).build();

        this.dbClient.deleteItem(deleteItemRequest);
      });
    }
  }

  private AttributeAccessApproval resolveAccessApproval(
      final AttributeAccessApproval accessApproval,
      final Collection<DocumentAttributeRecord> effectiveAttributes) {
    return accessApproval.resolve(effectiveAttributes).orElseThrow(() -> new ValidationException(
        List.of(new ResponseStatusValidationError(HttpStatus.UNAUTHORIZED,
            accessApproval.deniedMessage()))));
  }

  @Override
  public boolean restoreSoftDeletedDocument(final String siteId, final DocumentArtifact document) {

    boolean restored = false;

    var builder = new DocumentRecordBuilder().document(document);
    var softDeleteKey = builder.buildSoftDeleteKey(siteId);

    String documentId = document.documentId();

    final int limit = 100;

    Map<String, AttributeValue> attr = this.dbService.get(softDeleteKey);

    if (!attr.isEmpty()) {

      List<Map<String, AttributeValue>> list = new ArrayList<>();
      list.add(attr);

      Map<String, AttributeValue> startkey = null;
      QueryConfig config = new QueryConfig();

      Map<String, AttributeValue> keys = keysDocument(siteId, documentId);

      do {

        // THIS SEEMS WRONG?!?!?
        QueryResponse response = this.dbService.queryBeginsWith(config,
            fromS(SOFT_DELETE + keys.get(PK).s()), null, startkey, limit);

        List<Map<String, AttributeValue>> attrs = response.items().stream().toList();
        list.addAll(attrs);

        startkey = response.lastEvaluatedKey();

      } while (startkey != null && !startkey.isEmpty());

      restored = this.dbService.moveItems(list,
          new DocumentRestoreMoveAttributeFunction(siteId, document));

      if (this.interceptor != null) {
        AttributeValueToMap toMap = new AttributeValueToMap();

        list.forEach(i -> {
          if (i.containsKey("SK")) {
            String sk = i.get("SK").s();
            if (sk.startsWith("attr#") || sk.startsWith("softdelete#attr#")) {
              this.interceptor.restoreSoftDeletedDocumentAttribute(siteId, document,
                  toMap.apply(i));
            }
          }
        });

        this.interceptor.restoreSoftDeletedDocument(siteId, document, toMap.apply(attr));
      }

      if (document.artifactId() == null) {
        String path = attr.get("path").s();

        FolderIndexRecord record = createDocumentPath(siteId, documentId, path);

        WriteRequestBuilder writeBuilder =
            new WriteRequestBuilder().append(this.documentTableName, record.getAttributes(siteId));

        writeBuilder.batchWriteItem(this.dbClient);
      } else {
        updateDocumentHasArtifacts(siteId, documentId, Boolean.TRUE);
      }
    }

    return restored;
  }

  /**
   * Save Record.
   *
   * @param values {@link Map} {@link AttributeValue}
   */
  private void save(final Map<String, AttributeValue> values) {
    PutItemRequest put =
        PutItemRequest.builder().tableName(this.documentTableName).item(values).build();

    this.dbClient.putItem(put);
  }

  @Override
  public void saveDocument(final String siteId, final DocumentRecord documentRecord,
      final SaveDocumentOptions options) throws ValidationException {
    saveDocument(siteId, DocumentRecordSet.builder().documentRecord(documentRecord).build(),
        options);
  }

  @Override
  public void saveDocument(final String siteId, final DocumentRecordSet documentRecordSet,
      final SaveDocumentOptions options) throws ValidationException {

    DocumentRecord documentRecord = documentRecordSet.documentRecord();
    String documentId = documentRecord.documentId();

    // if artifactId set but no "root" document create it
    if (!isEmpty(documentRecord.artifactId())
        && !exists(siteId, DocumentArtifact.of(documentId, null))) {
      var rootDocumentRecordSet = createRootDocumentRecordSet(siteId, documentRecord);
      saveDocumentInternal(siteId, rootDocumentRecordSet, options);
    }

    saveDocumentInternal(siteId, documentRecordSet, options);

    if (!isEmpty(documentRecord.artifactId())) {
      updateDocumentHasArtifacts(siteId, documentId, Boolean.TRUE);
    }

    for (DocumentRecordSet childDoc : notNull(documentRecordSet.children())) {

      SaveDocumentOptions childLinkOptions = new SaveDocumentOptions()
          .timeToLive(getChildTimeToLive(childDoc, options)).setSkipDocumentEventBridge(true);

      DocumentRecordSet childDocumentLink = createChildDocumentLink(siteId, documentId, childDoc);
      saveDocumentInternal(siteId, childDocumentLink, childLinkOptions, documentId);

      SaveDocumentOptions childOptions = new SaveDocumentOptions()
          .accessApproval(options.getAccessApproval()).timeToLive(options.timeToLive());

      saveDocument(siteId, childDoc, childOptions);
    }
  }

  @Override
  public void saveDocumentAttributes(final String siteId, final DocumentArtifact document,
      final Collection<DocumentAttributeRecord> attributes,
      final AttributeValidationType validation, final AttributeAccessApproval accessApproval)
      throws ValidationException {

    DocumentRecord doc = new FindDocumentById().find(dbService, siteId, document);
    ValidationChecks.checkNotNull("document", doc);

    validateDocumentPath(siteId, doc.path(), null);

    DynamodbRecordTx tx =
        getSaveDocumentAttributesTx(siteId, document, doc, attributes, validation, accessApproval);

    saveDocumentAttributes(siteId, document, tx);
  }

  private void saveDocumentAttributes(final String siteId, final DocumentArtifact document,
      final DynamodbRecordTx tx) {

    if (tx != null) {

      List<Map<String, AttributeValue>> list =
          tx.saves().stream().map(k -> k.getAttributes(siteId)).toList();

      WriteRequestBuilder builder = new WriteRequestBuilder();
      builder.appends(this.documentTableName, list);

      Collection<DocumentAttributeRecord> attributesToDelete =
          (Collection<DocumentAttributeRecord>) tx.deletes();

      // delete any Object Locks
      deleteStorageObjectLock(siteId, document, attributesToDelete);

      // delete old composite keys
      deleteDocumentAttributes(builder, siteId, attributesToDelete);

      if (builder.batchWriteItem(this.dbClient)) {
        saveDocumentInterceptor(siteId, document, Collections.emptyMap(), Collections.emptyMap(),
            tx);
        deleteDocumentAttributesInterceptor(siteId, document, attributesToDelete);
      }
    }
  }

  /**
   * Save Document Date record, if it already doesn't exist.
   *
   * @param document {@link DocumentRecord}
   */
  private void saveDocumentDate(final DocumentRecord document) {

    Date insertedDate = document.insertedDate() != null ? document.insertedDate() : new Date();
    String shortdate = this.yyyymmddFormat.format(insertedDate);

    if (this.lastShortDate == null || !this.lastShortDate.equals(shortdate)) {

      this.lastShortDate = shortdate;

      Map<String, AttributeValue> values =
          Map.of(PK, AttributeValue.builder().s(PREFIX_DOCUMENT_DATE).build(), SK,
              AttributeValue.builder().s(shortdate).build());
      String conditionExpression = "attribute_not_exists(" + PK + ")";
      PutItemRequest put = PutItemRequest.builder().tableName(this.documentTableName)
          .conditionExpression(conditionExpression).item(values).build();

      try {
        this.dbClient.putItem(put).attributes();
      } catch (ConditionalCheckFailedException e) {
        // Conditional Check Fails on second insert attempt
      }
    }
  }

  @Override
  public DocumentFormat saveDocumentFormat(final String siteId, final DocumentFormat format) {

    Date insertedDate = format.getInsertedDate();
    String fulldate = this.df.format(insertedDate);

    Map<String, AttributeValue> pkvalues =
        keysDocumentFormats(siteId, format.getDocumentId(), format.getContentType());

    addS(pkvalues, "documentId", format.getDocumentId());
    addS(pkvalues, "inserteddate", fulldate);
    addS(pkvalues, "contentType", format.getContentType());
    addS(pkvalues, "userId", format.getUserId());

    save(pkvalues);

    return format;
  }

  private void saveDocumentInterceptor(final String siteId, final DocumentArtifact document,
      final Map<String, AttributeValue> current, final Map<String, AttributeValue> previous,
      final DynamodbRecordTx tx) {

    if (this.interceptor != null) {

      AttributeValueToMap toMap = new AttributeValueToMap();

      Map<String, Map<String, Object>> prevValues = new DocumentAttributeRecordToMap(true)
          .apply(siteId, (Collection<DocumentAttributeRecord>) tx.previousValues()).stream()
          .collect(Collectors.toMap(a -> (String) a.get("key"), Function.identity()));

      this.interceptor.saveDocument(siteId, document, toMap.apply(current), toMap.apply(previous));

      List<Map<String, Object>> attrs =
          notNull(tx.saves()).stream().map(a -> toMap.apply(a.getAttributes(siteId))).toList();

      Set<Object> saveKeys = attrs.stream().map(a -> a.get("key")).collect(Collectors.toSet());

      attrs.forEach(attr -> {
        Map<String, Object> prev =
            prevValues.getOrDefault((String) attr.get("key"), Collections.emptyMap());

        if (!prev.isEmpty()) {
          prev.put("documentId", document.documentId());
        }

        this.interceptor.saveDocumentAttribute(siteId, document, attr, prev);
      });

      List<Map<String, Object>> deleteAttrs =
          notNull(tx.deletes()).stream().map(a -> toMap.apply(a.getAttributes(siteId)))
              .filter(a -> !saveKeys.contains(a.get("key"))).toList();

      deleteAttrs
          .forEach(attr -> this.interceptor.deleteDocumentAttribute(siteId, document, false, attr));
    }
  }

  /**
   * Save Document.
   *
   * @param siteId {@link String}
   * @param set {@link DocumentRecordSet}
   * @param options {@link SaveDocumentOptions}
   * @throws ValidationException ValidationException
   */
  private void saveDocumentInternal(final String siteId, final DocumentRecordSet set,
      final SaveDocumentOptions options) throws ValidationException {
    saveDocumentInternal(siteId, set, options, null);
  }

  private void saveDocumentInternal(final String siteId, final DocumentRecordSet set,
      final SaveDocumentOptions options, final String parentDocumentId) throws ValidationException {

    DocumentRecord document = set.documentRecord();
    DocumentArtifact documentArtifact =
        DocumentArtifact.of(document.documentId(), document.artifactId());

    DocumentRecordBuilder builder =
        buildDocumentRecord(siteId, document, parentDocumentId, options);
    document = builder.build(siteId);
    DocumentRecord previous = builder.getPreviousValues();

    validateDocumentPath(siteId, document.path(), previous);

    List<Map<String, AttributeValue>> tagValues =
        getSaveTagsAttributes(siteId, documentArtifact, set.documentTagRecords());

    WriteRequestOperations writeOperations = new WriteRequestOperations();
    writeOperations.appendsBatch(this.documentTableName, tagValues);

    DynamodbRecordTx tx = getSaveDocumentAttributesTx(siteId, documentArtifact, document,
        set.documentAttributeRecords(), AttributeValidationType.FULL, options.getAccessApproval());

    writeOperations.appendsBatch(this.documentTableName,
        tx.saves().stream().map(a -> a.getAttributes(siteId)).toList());

    if (documentArtifact.artifactId() == null && isPathChanged(document, previous)) {
      String documentId = documentArtifact.documentId();
      FolderIndexRecord pathRecord = createFolders(siteId, documentId, builder, document.path());
      writeOperations.appendTransaction(this.documentTableName, pathRecord.getAttributes(siteId));

      removePreviousPath(siteId, previous, writeOperations);
    }

    document = builder.build(siteId);
    Map<String, AttributeValue> documentValues = document.getAttributes();

    writeOperations.appendTransaction(this.documentTableName, documentValues);

    Collection<DocumentAttributeRecord> deleteDocumentAttributes =
        (Collection<DocumentAttributeRecord>) tx.deletes();

    deleteDocumentAttributes(writeOperations.batchWriter(), siteId, deleteDocumentAttributes);

    if (writeOperations.execute(this.dbClient)) {

      saveDocumentInterceptor(siteId, documentArtifact, documentValues,
          previous != null ? previous.getAttributes() : null, tx);
      deleteDocumentAttributesInterceptor(siteId, documentArtifact, deleteDocumentAttributes);

      Collection<String> tagKeys = notNull(set.documentTagRecords()).stream()
          .map(DocumentTagRecord::tagKey).collect(Collectors.toSet());
      this.indexWriter.writeTagIndex(siteId, tagKeys);

      if (parentDocumentId == null && documentArtifact.artifactId() == null) {
        saveDocumentDate(document);
      }
    }
  }

  @Override
  public Preset savePreset(final String siteId, final String id, final String type,
      final Preset preset, final List<PresetTag> tags) {

    if (preset != null) {
      Date insertedDate = preset.getInsertedDate();
      String fulldate = this.df.format(insertedDate);

      Map<String, AttributeValue> pkvalues = keysPreset(siteId, preset.getId());
      addS(pkvalues, "inserteddate", fulldate);
      addS(pkvalues, "tagKey", preset.getName());
      addS(pkvalues, "type", preset.getType());
      addS(pkvalues, "userId", preset.getUserId());
      addS(pkvalues, "documentId", preset.getId());
      pkvalues.putAll(keysPresetGsi2(siteId, id, type, preset.getName()));

      save(pkvalues);
    }

    if (tags != null) {

      for (PresetTag tag : tags) {

        Date insertedDate = tag.getInsertedDate();
        String fulldate = this.df.format(insertedDate);

        Map<String, AttributeValue> pkvalues = keysPresetTag(siteId, id, tag.getKey());
        addS(pkvalues, "inserteddate", fulldate);
        addS(pkvalues, "userId", tag.getUserId());
        addS(pkvalues, "tagKey", tag.getKey());

        save(pkvalues);
      }
    }

    return preset;
  }

  /**
   * Set Last Short Date.
   *
   * @param date {@link String}
   */
  public void setLastShortDate(final String date) {
    this.lastShortDate = date;
  }

  private boolean shouldFallbackToLegacySoftDeletedDocuments(final Date start, final Date end,
      final String nextToken, final QueryResponse response) {
    return start == null && end == null && Strings.isEmpty(nextToken) && response.items().isEmpty();
  }

  private boolean shouldQueryLegacySoftDeletedDocuments(final Date start, final Date end,
      final String nextToken) {
    if (start != null || end != null || Strings.isEmpty(nextToken)) {
      return false;
    }

    Map<String, AttributeValue> startKey = new StringToMapAttributeValue().apply(nextToken);
    return startKey != null && !startKey.containsKey(GSI2_PK);
  }

  /**
   * Sort {@link DocumentRecord} to match DocumentIds {@link List}.
   *
   * @param documentIds {@link List} {@link String}
   * @param documents {@link List} {@link DocumentRecord}
   * @return {@link List} {@link DocumentRecord}
   */
  private List<DocumentRecord> sortByIds(final List<DocumentArtifact> documentIds,
      final List<DocumentRecord> documents) {
    Map<DocumentArtifact, DocumentRecord> map = documents.stream().collect(Collectors
        .toMap(a -> DocumentArtifact.of(a.documentId(), a.artifactId()), Function.identity()));
    return documentIds.stream().map(map::get).filter(java.util.Objects::nonNull)
        .collect(Collectors.toList());
  }

  @Override
  public void updateDocument(final String siteId, final DocumentArtifact document,
      final Map<String, AttributeValue> attributes) {

    var key = new DocumentRecordBuilder().document(document).buildKey(siteId);
    this.dbService.updateValues(fromS(key.pk()), fromS(key.sk()), attributes);
  }

  /**
   * Update Document Attributes from Attribute {@link Map}.
   * 
   * @param documentAttributes {@link Collection} {@link DocumentAttributeRecord}
   * @param attributeMap {@link Map}
   */
  private void updateDocumentAttributeFromAttributes(
      final Collection<DocumentAttributeRecord> documentAttributes,
      final Map<String, AttributeRecord> attributeMap) {
    documentAttributes.forEach(attribute -> {
      AttributeRecord ar = attributeMap.get(attribute.getKey());
      if (ar != null && AttributeDataType.WATERMARK.equals(ar.getDataType())) {
        attribute.setValueType(DocumentAttributeValueType.WATERMARK);
      }
    });
  }

  private void updateDocumentAttributeTimestamps(
      final Collection<DocumentAttributeRecord> attributes,
      final Collection<DocumentAttributeRecord> previousAttributes) {
    Map<String, DocumentAttributeRecord> previousByKey = previousAttributes.stream()
        .collect(Collectors.toMap(DynamodbRecordKeyPredicate::key, Function.identity()));
    Date now = new Date();

    for (DocumentAttributeRecord attribute : attributes) {
      DocumentAttributeRecord previous =
          previousByKey.get(DynamodbRecordKeyPredicate.key(attribute));
      Date insertedDate = previous != null ? previous.getInsertedDate() : now;
      Date lastModifiedDate = now;

      if (previous != null && getDocumentAttributeValueData(previous)
          .equals(getDocumentAttributeValueData(attribute))) {
        lastModifiedDate =
            previous.getLastModifiedDate() != null ? previous.getLastModifiedDate() : insertedDate;
      }

      attribute.setInsertedDate(insertedDate).setLastModifiedDate(lastModifiedDate);
    }
  }

  private void updateDocumentHasArtifacts(final String siteId, final String documentId,
      final Boolean hasArtifacts) {
    DocumentArtifact document = DocumentArtifact.of(documentId, null);

    if (exists(siteId, document)) {
      DynamoDbKey key = new DocumentRecordBuilder().document(document).buildKey(siteId);
      Map<String, AttributeValueUpdate> updateValues = Map.of("hasArtifacts",
          AttributeValueUpdate.builder().value(AttributeValue.fromBool(hasArtifacts)).build());
      this.dbService.updateItem(fromS(key.pk()), fromS(key.sk()), updateValues);
    }
  }

  private void updateDocumentHasArtifactsAfterArtifactDelete(final String siteId,
      final DocumentArtifact document, final boolean softDelete) {

    if (softDelete) {
      updateDocumentHasArtifacts(siteId, document.documentId(), Boolean.TRUE);
      return;
    }

    boolean hasArtifacts = hasArtifactDocuments(siteId, document.documentId())
        || hasSoftDeletedArtifactDocuments(siteId, document.documentId(), document.artifactId());
    updateDocumentHasArtifacts(siteId, document.documentId(), hasArtifacts);
  }

  @Override
  public void updateRetentionPolicyDispositionDateLastModified(final String siteId,
      final DocumentArtifact document, final Date lastModifiedDate) {

    QueryResult result = new QueryDocumentAttributesByKey(document, RETENTION_POLICY.getKey())
        .query(dbService, siteId, null, 2);

    if (!result.items().isEmpty()) {

      var dar = new DocumentAttributeRecord().getFromAttributes(siteId, result.items().getFirst());
      var entityRecord = getEntityRecord(siteId, dar);
      if (entityRecord != null) {

        if (DATE_LAST_MODIFIED.name().equals(DynamoDbTypes
            .toString(entityRecord.attributes().get(RETENTION_START_DATE_SOURCE_TYPE.getKey())))) {

          var documentRecord = new DocumentRecordBuilder().document(document)
              .lastModifiedDate(lastModifiedDate).build(siteId);

          dar = new RetentionDispositionCompositeAttribute()
              .getDocumentAttributeRecord(entityRecord, documentRecord, Collections.emptyList());

          saveDocumentAttributes(siteId, document, List.of(dar), AttributeValidationType.NONE,
              AttributeValidationAccess.ADMIN_UPDATE);
        }
      }
    }
  }

  @Override
  public void validateCanDeleteDocument(final String siteId, final DocumentArtifact document)
      throws ValidationException {
    if (document.artifactId() == null) {
      DocumentRecord root = findDocument(siteId, document);
      if (root != null && Boolean.TRUE.equals(root.hasArtifacts())) {
        throw new ValidationException(List.of(new ResponseStatusValidationError(HttpStatus.CONFLICT,
            "Document '" + document.documentId() + "' cannot be deleted while artifacts exist")));
      }
    }
  }

  private void validateDocumentAttributes(final List<SchemaAttributes> schemaAttributes,
      final String siteId, final DocumentArtifact document,
      final Collection<DocumentAttributeRecord> documentAttributes,
      final Collection<DocumentAttributeRecord> toBeDeleted,
      final List<DocumentAttributeRecord> previousDocumentAttributes,
      final AttributeValidation validation) throws ValidationException {

    Collection<ValidationError> errors = new ArrayList<>();

    AttributeAccessApproval accessApproval = validation.getAccessApproval();
    AttributeValidationAccess defaultAccess = accessApproval.defaultAccess();
    validateDocumentAttributes(siteId, document, documentAttributes, defaultAccess, errors);

    if (errors.isEmpty()) {

      Collection<DocumentAttributeRecord> concat = Objects
          .concat(Objects.concat(documentAttributes, toBeDeleted), previousDocumentAttributes);
      Map<String, AttributeRecord> attributeRecordMap =
          this.attributeValidator.getAttributeRecordMap(siteId, concat);

      updateDocumentAttributeFromAttributes(documentAttributes, attributeRecordMap);

      Set<String> toBeAddedKeys = documentAttributes.stream().map(DocumentAttributeRecord::getKey)
          .collect(Collectors.toSet());
      List<String> toBeDeletedKeys = toBeDeleted.stream().map(DocumentAttributeRecord::getKey)
          .filter(k -> !toBeAddedKeys.contains(k)).toList();
      errors = this.attributeValidator.validateDeleteAttributes(schemaAttributes, toBeDeletedKeys,
          attributeRecordMap, accessApproval);

      if (errors.isEmpty()) {
        switch (validation.getValidationType()) {
          case FULL -> errors = this.attributeValidator.validateFullAttribute(schemaAttributes,
              siteId, documentAttributes, attributeRecordMap, accessApproval);
          case PARTIAL ->
            errors = this.attributeValidator.validatePartialAttribute(schemaAttributes, siteId,
                documentAttributes, attributeRecordMap, accessApproval);
          case NONE -> {
          }
          default -> throw new IllegalArgumentException("Unexpected value: " + validation);
        }
      }
    }

    postValidateDocumentAttributeErrors(siteId, document, defaultAccess, errors);

    if (!errors.isEmpty()) {
      throw new ValidationException(errors);
    }
  }

  private void validateDocumentAttributes(final String siteId, final DocumentArtifact document,
      final Collection<DocumentAttributeRecord> documentAttributes,
      final AttributeValidationAccess validationAccess, final Collection<ValidationError> errors) {

    validateDocumentAttributesExist(siteId, document, documentAttributes, validationAccess, errors);

    validateDocumentRelationships(siteId, document, documentAttributes, errors);

    validateDocumentDerivedAttributes(documentAttributes, errors);
  }

  /**
   * Validate Document Attributes Exist when creating new ones.
   *
   * @param siteId {@link String}
   * @param document {@link DocumentArtifact}
   * @param documentAttributes {@link Collection} {@link DocumentAttributeRecord}
   * @param validationAccess {@link AttributeValidationAccess}
   * @param errors {@link Collection} {@link ValidationError}
   */
  private void validateDocumentAttributesExist(final String siteId, final DocumentArtifact document,
      final Collection<DocumentAttributeRecord> documentAttributes,
      final AttributeValidationAccess validationAccess, final Collection<ValidationError> errors) {

    if (AttributeValidationAccess.CREATE.equals(validationAccess)
        || AttributeValidationAccess.ADMIN_CREATE.equals(validationAccess)) {

      Set<String> keys = documentAttributes.stream()
          .filter(a -> !DocumentAttributeValueType.COMPOSITE_STRING.equals(a.getValueType()))
          .map(DocumentAttributeRecord::getKey)
          .filter(k -> !AttributeKeyReserved.RELATIONSHIPS.getKey().equals(k))
          .collect(Collectors.toSet());

      keys.forEach(key -> {

        List<DocumentAttributeRecord> documentAttribute =
            findDocumentAttribute(siteId, document, key, 1);

        if (!documentAttribute.isEmpty()) {
          errors.add(new ValidationErrorImpl().key(key)
              .error("document attribute '" + key + "' already exists"));
        }
      });
    }
  }

  private void validateDocumentDerivedAttributes(
      final Collection<DocumentAttributeRecord> documentAttributes,
      final Collection<ValidationError> errors) {

    var derivedKeys = AttributeKeyReserved.getDerivedAttributes().stream()
        .filter(a -> !AttributeDerivedType.STORED_DERIVED.equals(a.getDerivedType()))
        .map(AttributeKeyReserved::getKey).collect(Collectors.toSet());
    documentAttributes.forEach(da -> {
      if (derivedKeys.contains(da.getKey())) {
        errors.add(
            new ValidationErrorImpl().key(da.getKey()).error("attribute key is derived reserved"));
      }
    });
  }

  private void validateDocumentPath(final String siteId, final String path,
      final DocumentRecord previous) {

    if (!isEmpty(path)) {
      String parent = new FindFolderParentByPath().apply(path);
      folderIndexProcessor.validateFolderPermissions(siteId, parent, ApiPermission.WRITE);
    }

    if (previous != null) {
      String parent = new FindFolderParentByPath().apply(previous.path());
      folderIndexProcessor.validateFolderPermissions(siteId, parent, ApiPermission.WRITE);
    }
  }

  private void validateDocumentRelationships(final String siteId, final DocumentArtifact document,
      final Collection<DocumentAttributeRecord> documentAttributes,
      final Collection<ValidationError> errors) {

    List<DocumentAttributeRecord> relationships = documentAttributes.stream()
        .filter(a -> AttributeKeyReserved.RELATIONSHIPS.getKey().equals(a.getKey())).toList();

    List<String> docIds = relationships.stream().map(r -> {
      String s = !isEmpty(r.getStringValue()) ? r.getStringValue() : "#";
      return s.substring(s.indexOf("#") + 1);
    }).filter(d -> !d.equals(document.documentId())).toList();

    List<DynamoDbKey> keys = docIds.stream().map(id -> {
      Map<String, AttributeValue> val = keysDocument(siteId, id);
      return new DynamoDbKey(val.get(PK).s(), val.get(SK).s(), "", "", "", "");
    }).toList();

    Collection<DynamoDbKey> exists = this.dbService.exists(keys);
    if (exists.size() != relationships.size()) {

      List<String> existIds = exists.stream().map(DynamoDbKey::pk)
          .map(SiteIdKeyGenerator::getDocumentId).map(s -> s.replace(PREFIX_DOCS, "")).toList();

      com.formkiq.strings.Strings.complement(docIds, existIds).forEach(id -> errors
          .add(new ValidationErrorImpl().key(id).error("document '" + id + "' does not exist")));
    }
  }

}
