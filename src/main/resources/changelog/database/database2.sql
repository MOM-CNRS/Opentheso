--
-- PostgreSQL database dump
--

-- Dumped from database version 16.2
-- Dumped by pg_dump version 18.0

-- Started on 2026-02-11 15:29:08 CET

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- TOC entry 2 (class 3079 OID 192735)
-- Name: pg_trgm; Type: EXTENSION; Schema: -; Owner: -
--

CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;


--
-- TOC entry 4529 (class 0 OID 0)
-- Dependencies: 2
-- Name: EXTENSION pg_trgm; Type: COMMENT; Schema: -; Owner: -
--

COMMENT ON EXTENSION pg_trgm IS 'text similarity measurement and index searching based on trigrams';


--
-- TOC entry 3 (class 3079 OID 192816)
-- Name: unaccent; Type: EXTENSION; Schema: -; Owner: -
--

CREATE EXTENSION IF NOT EXISTS unaccent WITH SCHEMA public;


--
-- TOC entry 4530 (class 0 OID 0)
-- Dependencies: 3
-- Name: EXTENSION unaccent; Type: COMMENT; Schema: -; Owner: -
--

COMMENT ON EXTENSION unaccent IS 'text search dictionary that removes accents';


--
-- TOC entry 1058 (class 1247 OID 192824)
-- Name: alignement_format; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.alignement_format AS ENUM (
    'skos',
    'json',
    'xml'
    );


--
-- TOC entry 1061 (class 1247 OID 192832)
-- Name: alignement_type_rqt; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.alignement_type_rqt AS ENUM (
    'SPARQL',
    'REST'
    );


--
-- TOC entry 1064 (class 1247 OID 192838)
-- Name: auth_method; Type: TYPE; Schema: public; Owner: -
--

CREATE TYPE public.auth_method AS ENUM (
    'DB',
    'LDAP',
    'FILE',
    'test'
    );


--
-- TOC entry 431 (class 1255 OID 192847)
-- Name: f_unaccent(text); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.f_unaccent(text) RETURNS text
    LANGUAGE sql IMMUTABLE
AS $_$
SELECT public.unaccent('public.unaccent', $1)
$_$;


--
-- TOC entry 362 (class 1255 OID 192848)
-- Name: naturalsort(text); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.naturalsort(text) RETURNS bytea
    LANGUAGE sql IMMUTABLE STRICT
AS $_$
select string_agg(convert_to(coalesce(r[2], length(length(r[1])::text) || length(r[1])::text || r[1]), 'SQL_ASCII'),'\x00')
from regexp_matches($1, '0*([0-9]+)|([^0-9]+)', 'g') r;
$_$;


--
-- TOC entry 396 (class 1255 OID 192849)
-- Name: opentheso_add_alignements(text); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_add_alignements(IN alignements text)
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    alignements_rec record;
    array_string text[];
BEGIN

    FOR alignements_rec IN SELECT unnest(string_to_array(alignements, seperateur)) AS alignement_value
        LOOP
            SELECT string_to_array(alignements_rec.alignement_value, sous_seperateur) INTO array_string;
            Insert into alignement (author, concept_target, thesaurus_target, uri_target, alignement_id_type, internal_id_thesaurus, internal_id_concept)
            values (CAST(array_string[1] AS int), array_string[2], array_string[3], array_string[4], CAST(array_string[5] AS int), array_string[6], array_string[7]) ON CONFLICT DO NOTHING;
        END LOOP;
END;
$$;


--
-- TOC entry 413 (class 1255 OID 192850)
-- Name: opentheso_add_concept_dcterms(character varying, character varying, text); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_add_concept_dcterms(IN id_concept character varying, IN id_thesaurus character varying, IN dcterms text)
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';
    dcterms_rec record;
    array_string   text[];
BEGIN
    --label.getLabel() + SOUS_SEPERATEUR + label.getLanguage()
    FOR dcterms_rec IN SELECT unnest(string_to_array(dcterms, seperateur)) AS term_value
        LOOP
            SELECT string_to_array(dcterms_rec.term_value, sous_seperateur) INTO array_string;

            Insert into concept_dcterms (id_concept, id_thesaurus, name, value, language)
            values (id_concept, id_thesaurus, array_string[1], array_string[2], array_string[3]) ON CONFLICT DO NOTHING;
        END LOOP;
END;
$$;


--
-- TOC entry 341 (class 1255 OID 192851)
-- Name: opentheso_add_custom_relations(character varying, text); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_add_custom_relations(IN id_thesaurus character varying, IN relations text)
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    relations_rec record;
    array_string   text[];
BEGIN

    FOR relations_rec IN SELECT unnest(string_to_array(relations, seperateur)) AS relation_value
        LOOP
            SELECT string_to_array(relations_rec.relation_value, sous_seperateur) INTO array_string;

            INSERT INTO hierarchical_relationship (id_concept1, id_thesaurus, role, id_concept2)
            VALUES (array_string[1], id_thesaurus, array_string[2], array_string[3]) ON CONFLICT DO NOTHING;
        END LOOP;
END;
$$;


--
-- TOC entry 395 (class 1255 OID 192852)
-- Name: opentheso_add_external_images(character varying, character varying, integer, text); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_add_external_images(IN id_thesaurus character varying, IN id_concept character varying, IN id_user integer, IN images text)
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';
    images_rec record;
    array_string text[];
BEGIN

    FOR images_rec IN SELECT unnest(string_to_array(images, seperateur)) AS image_value
        LOOP
            SELECT string_to_array(images_rec.image_value, sous_seperateur) INTO array_string;
            Insert into external_images (id_concept, id_thesaurus, id_user, image_name, image_copyright, external_uri, image_creator)
            values (id_concept, id_thesaurus, id_user, array_string[1], array_string[2], array_string[3], array_string[4]);
        END LOOP;
END;
$$;


--
-- TOC entry 415 (class 1255 OID 193705)
-- Name: opentheso_add_facet(character varying, integer, character varying, character varying, text, text, text); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_add_facet(IN id_facet character varying, IN id_user integer, IN id_thesaurus character varying, IN id_conceotparent character varying, IN labels text, IN membres text, IN notes text)
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    label_rec record;
    membres_rec record;
    array_string   text[];
    isFirst boolean;
BEGIN
    isFirst = false;
    FOR label_rec IN SELECT unnest(string_to_array(labels, seperateur)) AS label_value
        LOOP
            SELECT string_to_array(label_rec.label_value, sous_seperateur) INTO array_string;

            if (isFirst = false) then
                isFirst = true;
                INSERT INTO node_label(id_facet, id_thesaurus, lexical_value, created, modified, lang)
                VALUES (id_facet, id_thesaurus, array_string[1], CURRENT_DATE, CURRENT_DATE, array_string[2]);

                INSERT INTO thesaurus_array(id_thesaurus, id_concept_parent, id_facet) VALUES (id_thesaurus, id_conceotParent, id_facet) ON CONFLICT DO NOTHING;
            ELSE
                Insert into node_label (id_facet, id_thesaurus, lexical_value, lang) values (id_facet, id_thesaurus, array_string[1], array_string[2]);
            END IF;
        END LOOP;

    FOR membres_rec IN SELECT unnest(string_to_array(membres, seperateur)) AS membre_value
        LOOP
            INSERT INTO concept_facet(id_facet, id_thesaurus, id_concept) VALUES (id_facet, id_thesaurus, membres_rec.membre_value) ON CONFLICT DO NOTHING;
        END LOOP;
    IF (notes IS NOT NULL AND notes != 'null') THEN
        -- 'value@typeCode@lang@id_term'
        CALL opentheso_add_notes(id_facet, id_thesaurus, id_user, notes);
    END IF;
END;
$$;


--
-- TOC entry 393 (class 1255 OID 192854)
-- Name: opentheso_add_gps(character varying, character varying, text); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_add_gps(IN id_concept character varying, IN id_thesaurus character varying, IN gpslist text)
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    pos numeric;
    gps_rec record;
    array_string   text[];
BEGIN
    pos = 1;
    FOR gps_rec IN SELECT unnest(string_to_array(gpsList, seperateur)) AS gps_value
        LOOP
            SELECT string_to_array(gps_rec.gps_value, sous_seperateur) INTO array_string;
            IF array_string[1] IS NOT NULL THEN
                insert into gps(position, id_concept, id_theso, latitude, longitude)
                values (pos, id_concept, id_thesaurus, CAST (array_string[1] AS double precision), CAST (array_string[2] AS double precision));
                pos = pos + 1;
            END IF;
        END LOOP;
END;
$$;


--
-- TOC entry 414 (class 1255 OID 192855)
-- Name: opentheso_add_hierarchical_relations(character varying, text); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_add_hierarchical_relations(IN id_thesaurus character varying, IN relations text)
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    relations_rec record;
    array_string   text[];
BEGIN

    FOR relations_rec IN SELECT unnest(string_to_array(relations, seperateur)) AS relation_value
        LOOP
            SELECT string_to_array(relations_rec.relation_value, sous_seperateur) INTO array_string;

            INSERT INTO hierarchical_relationship (id_concept1, id_thesaurus, role, id_concept2)
            VALUES (array_string[1], id_thesaurus, array_string[2], array_string[3]) ON CONFLICT DO NOTHING;
        END LOOP;
END;
$$;


--
-- TOC entry 340 (class 1255 OID 192856)
-- Name: opentheso_add_new_concept(character varying, character varying, integer, character varying, text, character varying, character varying, boolean, character varying, character varying, text, text, text, text, text, text, text, text, boolean, text, date, date, text); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_add_new_concept(IN id_thesaurus character varying, IN id_con character varying, IN id_user integer, IN conceptstatus character varying, IN concepttype text, IN notationconcept character varying, IN id_ark character varying, IN istopconcept boolean, IN id_handle character varying, IN id_doi character varying, IN prefterms text, IN relation_hiarchique text, IN custom_relation text, IN notes text, IN non_pref_terms text, IN alignements text, IN images text, IN idsconceptsreplaceby text, IN isgpspresent boolean, IN gps text, IN created date, IN modified date, IN concept_dcterms text)
    LANGUAGE plpgsql
AS $$
DECLARE
    id_new_concet character varying;
    seperateur constant varchar := '##';
    concept_Rep_rec record;
BEGIN

    Insert into concept (id_concept, id_thesaurus, id_ark, created, modified, status, concept_type, notation, top_concept, id_handle, id_doi, creator, contributor, gps)
    values (id_con, id_thesaurus, id_ark, created, modified, conceptStatus, conceptType, notationConcept, isTopConcept, id_handle, id_doi, id_user, id_user, isGpsPresent) ;

    SELECT concept.id_concept INTO id_new_concet FROM concept WHERE concept.id_concept = id_con;

    IF (id_new_concet IS NOT NULL) THEN

        IF (prefterms IS NOT NULL AND prefterms != 'null') THEN
            -- 'lexical_value@lang@source@status@createed@modified'
            CALL opentheso_add_terms(id_new_concet, id_thesaurus, id_new_concet, id_user, prefterms);
        END IF;

        IF (relation_hiarchique IS NOT NULL AND relation_hiarchique != 'null') THEN
            -- 'id_concept1@role@id_concept2'
            CALL opentheso_add_hierarchical_relations(id_thesaurus, relation_hiarchique);
        END IF;

        IF (custom_relation IS NOT NULL AND custom_relation != 'null') THEN
            -- 'id_concept1@role@id_concept2'
            CALL opentheso_add_custom_relations(id_thesaurus, custom_relation);
        END IF;

        IF (concept_dcterms IS NOT NULL AND concept_dcterms != 'null') THEN
            -- 'creator@@miled@@fr##contributor@@zozo@@fr'
            CALL opentheso_add_concept_dcterms(id_new_concet, id_thesaurus, concept_dcterms);
        END IF;

        IF (notes IS NOT NULL AND notes != 'null') THEN
            -- 'value@typeCode@lang@id_term'
            CALL opentheso_add_notes(id_new_concet, id_thesaurus, id_user, notes);
        END IF;

        IF (non_pref_terms IS NOT NULL AND non_pref_terms != 'null') THEN
            -- 'id_term@lexical_value@lang@id_thesaurus@source@status@hiden'
            CALL opentheso_add_non_preferred_term(id_thesaurus, id_user, non_pref_terms);
        END IF;

        IF (images IS NOT NULL AND images != 'null') THEN
            -- 'url1##url2'
            CALL opentheso_add_external_images(id_thesaurus, id_new_concet, id_user, images);
        END IF;

        IF (alignements IS NOT NULL AND alignements != 'null') THEN
            -- 'author@concept_target@thesaurus_target@uri_target@alignement_id_type@internal_id_thesaurus@internal_id_concept'
            CALL opentheso_add_alignements(alignements);
        END IF;

        IF (idsConceptsReplaceBy IS NOT NULL AND idsConceptsReplaceBy != 'null') THEN
            FOR concept_Rep_rec IN SELECT unnest(string_to_array(idsConceptsReplaceBy, seperateur)) AS idConceptReplaceBy
                LOOP
                    Insert into concept_replacedby (id_concept1, id_concept2, id_thesaurus, id_user)
                    values(id_new_concet, concept_Rep_rec.idConceptReplaceBy, id_thesaurus, id_user);
                END LOOP;
        END IF;

        IF (gps IS NOT NULL AND gps != 'null') THEN
            CALL opentheso_add_gps(id_new_concet, id_thesaurus, gps);
        END IF;
    END IF;
END;
$$;


--
-- TOC entry 388 (class 1255 OID 192857)
-- Name: opentheso_add_non_preferred_term(character varying, integer, text); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_add_non_preferred_term(IN id_thesaurus character varying, IN id_user integer, IN non_pref_terms text)
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    non_pref_rec record;
    array_string   text[];
BEGIN

    FOR non_pref_rec IN SELECT unnest(string_to_array(non_pref_terms, seperateur)) AS non_pref_value
        LOOP
            SELECT string_to_array(non_pref_rec.non_pref_value, sous_seperateur) INTO array_string;
            -- 'id_term@lexical_value@lang@id_thesaurus@source@status@hiden'
            Insert into non_preferred_term (id_term, lexical_value, lang, id_thesaurus, source, status, hiden)
            values (array_string[1], array_string[2], array_string[3], array_string[4], array_string[5], array_string[6], CAST(array_string[7] AS BOOLEAN)) ON CONFLICT DO NOTHING;

            Insert into non_preferred_term_historique (id_term, lexical_value, lang, id_thesaurus, source, status, id_user, action)
            values (array_string[1], array_string[2], array_string[3], id_thesaurus, array_string[4], array_string[5], id_user, 'ADD') ON CONFLICT DO NOTHING;
        END LOOP;
END;
$$;


--
-- TOC entry 339 (class 1255 OID 192858)
-- Name: opentheso_add_notes(character varying, character varying, integer, text); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_add_notes(IN id_concept character varying, IN id_thesaurus character varying, IN id_user integer, IN notes text)
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    notes_rec record;
    array_string   text[];
BEGIN

    FOR notes_rec IN SELECT unnest(string_to_array(notes, seperateur)) AS note_value
        LOOP
            SELECT string_to_array(notes_rec.note_value, sous_seperateur) INTO array_string;

            insert into note (notetypecode, id_thesaurus, lang, lexicalvalue, id_user, identifier)
            values (array_string[2], id_thesaurus, array_string[3], array_string[1], id_user, id_concept);
            Insert into note_historique (notetypecode, id_thesaurus, id_concept, lang, lexicalvalue, action_performed, id_user)
            values (array_string[2], id_thesaurus, id_concept, array_string[3], array_string[1], 'add', id_user);
        END LOOP;
END;
$$;


--
-- TOC entry 410 (class 1255 OID 192859)
-- Name: opentheso_add_terms(character varying, character varying, character varying, integer, text); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_add_terms(IN id_term character varying, IN id_thesaurus character varying, IN id_concept character varying, IN id_user integer, IN terms text)
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';
    term_rec record;
    array_string   text[];
BEGIN
    --label.getLabel() + SOUS_SEPERATEUR + label.getLanguage()
    FOR term_rec IN SELECT unnest(string_to_array(terms, seperateur)) AS term_value
        LOOP
            SELECT string_to_array(term_rec.term_value, sous_seperateur) INTO array_string;

            Insert into term (id_term, lexical_value, lang, id_thesaurus, created, modified, source, status, contributor)
            values (id_term, array_string[1], array_string[2], id_thesaurus, CURRENT_DATE, CURRENT_DATE, '', '', id_user) ;
        END LOOP;

    -- Insert link term
    Insert into preferred_term (id_concept, id_term, id_thesaurus) values (id_concept, id_term, id_thesaurus) ;
END;
$$;


--
-- TOC entry 337 (class 1255 OID 192860)
-- Name: opentheso_deduplicate_notes(); Type: PROCEDURE; Schema: public; Owner: -
--

CREATE PROCEDURE public.opentheso_deduplicate_notes()
    LANGUAGE plpgsql
AS $$
DECLARE
    theso_rec record;
    lang_rec record;
    notes_id record;
    notes_rec record;

    notes_temp character varying;
    notes_concat character varying;
    notes_tab character varying[];
BEGIN
    -- on récupère tous les thésaurus
    FOR theso_rec IN (SELECT id_thesaurus from thesaurus)
        LOOP


            -- on récupère toutes les langues d'un thésaurus
            FOR lang_rec IN SELECT * from opentheso_get_all_lang_of_theso(theso_rec.id_thesaurus)
                LOOP




                    -- on récupère toutes les notes en double dans une langue et par concept pour definition
                    FOR notes_id IN (select identifier from note
                                     where
                                         id_thesaurus = theso_rec.id_thesaurus
                                       and
                                         lang = lang_rec.id_lang
                                       and notetypecode = 'definition'
                                       and identifier in (select id_concept from concept where id_thesaurus = theso_rec.id_thesaurus)
                                     group by identifier having count(*) > 1)
                        LOOP


                            -- définition
                            notes_concat := '';
                            notes_tab := ARRAY[]::character varying[];
                            --RAISE NOTICE 'idTheso : %, idNote : %, type : %', theso_rec.id_thesaurus,  notes_id.identifier, 'definition';

                            -- on boucle sur toutes les notes en double pour les concaténer
                            FOR notes_rec IN select * from note where identifier = notes_id.identifier
                                                                  and notetypecode = 'definition'
                                                                  and id_thesaurus = theso_rec.id_thesaurus
                                                                  and lang = lang_rec.id_lang
                                LOOP
                                    -- Vérifier si l'élément existe déjà dans le tableau
                                    IF NOT notes_rec.lexicalvalue = ANY(notes_tab) THEN
                                        notes_tab := array_append(notes_tab, notes_rec.lexicalvalue);
                                    end if;
                                END LOOP;

                            FOREACH notes_temp IN ARRAY notes_tab
                                LOOP
                                    --RAISE NOTICE '%', notes_concat;
                                    if notes_concat = '' THEN
                                        notes_concat := notes_temp;
                                    else
                                        notes_concat := notes_concat ||  '</br>' || notes_temp;
                                    end if;
                                END LOOP;
                            -- RAISE NOTICE '%', notes_concat;

                            -- suppression des lignes en double
                            delete from note where
                                note.id_thesaurus = theso_rec.id_thesaurus
                                               and note.identifier = notes_id.identifier
                                               and lang = lang_rec.id_lang
                                               and notetypecode = 'definition';

                            -- ajout des notes concaténées
                            insert into note (id, notetypecode, id_thesaurus, id_term, id_concept,
                                              lang, lexicalvalue, created, modified, id_user, notesource, identifier)
                            values (notes_rec.id, notes_rec.notetypecode, notes_rec.id_thesaurus,
                                    notes_rec.id_term, notes_rec.id_concept,
                                    notes_rec.lang, notes_concat,
                                    notes_rec.created, notes_rec.modified,
                                    notes_rec.id_user, notes_rec.notesource, notes_rec.identifier);

                            -- fin de traitement pour les définitions
                        END LOOP;



                    -- on récupère toutes les notes en double dans une langue et par concept pour note
                    FOR notes_id IN (select identifier from note
                                     where
                                         id_thesaurus = theso_rec.id_thesaurus
                                       and
                                         lang = lang_rec.id_lang
                                       and notetypecode = 'note'
                                       and identifier in (select id_concept from concept where id_thesaurus = theso_rec.id_thesaurus)
                                     group by identifier having count(*) > 1)
                        LOOP

                            -- note
                            notes_concat := '';
                            notes_tab := ARRAY[]::character varying[];
                            --RAISE NOTICE 'idTheso : %, idNote : %, type : %', theso_rec.id_thesaurus,  notes_id.identifier, 'definition';
                            FOR notes_rec IN select * from note where identifier = notes_id.identifier
                                                                  and notetypecode = 'note'
                                                                  and id_thesaurus = theso_rec.id_thesaurus
                                                                  and lang = lang_rec.id_lang
                                LOOP
                                    -- Vérifier si l'élément existe déjà dans le tableau
                                    IF NOT notes_rec.lexicalvalue = ANY(notes_tab) THEN
                                        notes_tab := array_append(notes_tab, notes_rec.lexicalvalue);
                                    end if;
                                END LOOP;

                            FOREACH notes_temp IN ARRAY notes_tab LOOP
                                    --RAISE NOTICE '%', notes_concat;
                                    if notes_concat = '' THEN
                                        notes_concat := notes_temp;
                                    else
                                        notes_concat := notes_concat ||  '</br>' || notes_temp;
                                    end if;
                                END LOOP;
                            -- RAISE NOTICE '%', notes_concat;

                            -- suppression des lignes en double
                            delete from note where
                                note.id_thesaurus = theso_rec.id_thesaurus
                                               and note.identifier = notes_id.identifier
                                               and lang = lang_rec.id_lang
                                               and notetypecode = 'note';

                            -- ajout des notes concaténées
                            insert into note (id, notetypecode, id_thesaurus, id_term, id_concept,
                                              lang, lexicalvalue, created, modified, id_user, notesource, identifier)
                            values (notes_rec.id, notes_rec.notetypecode, notes_rec.id_thesaurus,
                                    notes_rec.id_term, notes_rec.id_concept,
                                    notes_rec.lang, notes_concat,
                                    notes_rec.created, notes_rec.modified,
                                    notes_rec.id_user, notes_rec.notesource, notes_rec.identifier);


                            -- fin de traitement pour les notes
                        END LOOP;


                    -- on récupère toutes les notes en double dans une langue et par concept pour changeNote
                    FOR notes_id IN (select identifier from note
                                     where
                                         id_thesaurus = theso_rec.id_thesaurus
                                       and
                                         lang = lang_rec.id_lang
                                       and notetypecode = 'changeNote'
                                       and identifier in (select id_concept from concept where id_thesaurus = theso_rec.id_thesaurus)
                                     group by identifier having count(*) > 1)
                        LOOP

                            -- changeNote
                            notes_concat := '';
                            notes_tab := ARRAY[]::character varying[];
                            --RAISE NOTICE 'idTheso : %, idNote : %, type : %', theso_rec.id_thesaurus,  notes_id.identifier, 'definition';
                            FOR notes_rec IN select * from note where identifier = notes_id.identifier
                                                                  and notetypecode = 'changeNote'
                                                                  and id_thesaurus = theso_rec.id_thesaurus
                                                                  and lang = lang_rec.id_lang
                                LOOP
                                    -- Vérifier si l'élément existe déjà dans le tableau
                                    IF NOT notes_rec.lexicalvalue = ANY(notes_tab) THEN
                                        notes_tab := array_append(notes_tab, notes_rec.lexicalvalue);
                                    end if;
                                END LOOP;

                            FOREACH notes_temp IN ARRAY notes_tab LOOP
                                    --RAISE NOTICE '%', notes_concat;
                                    if notes_concat = '' THEN
                                        notes_concat := notes_temp;
                                    else
                                        notes_concat := notes_concat ||  '</br>' || notes_temp;
                                    end if;
                                END LOOP;
                            -- RAISE NOTICE '%', notes_concat;

                            -- suppression des lignes en double
                            delete from note where
                                note.id_thesaurus = theso_rec.id_thesaurus
                                               and note.identifier = notes_id.identifier
                                               and lang = lang_rec.id_lang
                                               and notetypecode = 'changeNote';

                            -- ajout des notes concaténées
                            insert into note (id, notetypecode, id_thesaurus, id_term, id_concept,
                                              lang, lexicalvalue, created, modified, id_user, notesource, identifier)
                            values (notes_rec.id, notes_rec.notetypecode, notes_rec.id_thesaurus,
                                    notes_rec.id_term, notes_rec.id_concept,
                                    notes_rec.lang, notes_concat,
                                    notes_rec.created, notes_rec.modified,
                                    notes_rec.id_user, notes_rec.notesource, notes_rec.identifier);

                        END LOOP;



                    -- on récupère toutes les notes en double dans une langue et par concept pour editorialNote
                    FOR notes_id IN (select identifier from note
                                     where
                                         id_thesaurus = theso_rec.id_thesaurus
                                       and
                                         lang = lang_rec.id_lang
                                       and notetypecode = 'editorialNote'
                                       and identifier in (select id_concept from concept where id_thesaurus = theso_rec.id_thesaurus)
                                     group by identifier having count(*) > 1)
                        LOOP
                            -- editorialNote
                            notes_concat := '';
                            notes_tab := ARRAY[]::character varying[];
                            --RAISE NOTICE 'idTheso : %, idNote : %, type : %', theso_rec.id_thesaurus,  notes_id.identifier, 'definition';
                            FOR notes_rec IN select * from note where identifier = notes_id.identifier
                                                                  and notetypecode = 'editorialNote'
                                                                  and id_thesaurus = theso_rec.id_thesaurus
                                                                  and lang = lang_rec.id_lang
                                LOOP
                                    -- Vérifier si l'élément existe déjà dans le tableau
                                    IF NOT notes_rec.lexicalvalue = ANY(notes_tab) THEN
                                        notes_tab := array_append(notes_tab, notes_rec.lexicalvalue);
                                    end if;
                                END LOOP;

                            FOREACH notes_temp IN ARRAY notes_tab LOOP
                                    --RAISE NOTICE '%', notes_concat;
                                    if notes_concat = '' THEN
                                        notes_concat := notes_temp;
                                    else
                                        notes_concat := notes_concat ||  '</br>' || notes_temp;
                                    end if;
                                END LOOP;
                            -- RAISE NOTICE '%', notes_concat;

                            -- suppression des lignes en double
                            delete from note where
                                note.id_thesaurus = theso_rec.id_thesaurus
                                               and note.identifier = notes_id.identifier
                                               and lang = lang_rec.id_lang
                                               and notetypecode = 'editorialNote';

                            -- ajout des notes concaténées
                            insert into note (id, notetypecode, id_thesaurus, id_term, id_concept,
                                              lang, lexicalvalue, created, modified, id_user, notesource, identifier)
                            values (notes_rec.id, notes_rec.notetypecode, notes_rec.id_thesaurus,
                                    notes_rec.id_term, notes_rec.id_concept,
                                    notes_rec.lang, notes_concat,
                                    notes_rec.created, notes_rec.modified,
                                    notes_rec.id_user, notes_rec.notesource, notes_rec.identifier);

                        END LOOP;



                    -- on récupère toutes les notes en double dans une langue et par concept pour example
                    FOR notes_id IN (select identifier from note
                                     where
                                         id_thesaurus = theso_rec.id_thesaurus
                                       and
                                         lang = lang_rec.id_lang
                                       and notetypecode = 'example'
                                       and identifier in (select id_concept from concept where id_thesaurus = theso_rec.id_thesaurus)
                                     group by identifier having count(*) > 1)
                        LOOP

                            -- example
                            notes_concat := '';
                            notes_tab := ARRAY[]::character varying[];
                            --RAISE NOTICE 'idTheso : %, idNote : %, type : %', theso_rec.id_thesaurus,  notes_id.identifier, 'definition';
                            FOR notes_rec IN select * from note where identifier = notes_id.identifier
                                                                  and notetypecode = 'example'
                                                                  and id_thesaurus = theso_rec.id_thesaurus
                                                                  and lang = lang_rec.id_lang
                                LOOP
                                    -- Vérifier si l'élément existe déjà dans le tableau
                                    IF NOT notes_rec.lexicalvalue = ANY(notes_tab) THEN
                                        notes_tab := array_append(notes_tab, notes_rec.lexicalvalue);
                                    end if;
                                END LOOP;

                            FOREACH notes_temp IN ARRAY notes_tab LOOP
                                    --RAISE NOTICE '%', notes_concat;
                                    if notes_concat = '' THEN
                                        notes_concat := notes_temp;
                                    else
                                        notes_concat := notes_concat ||  '</br>' || notes_temp;
                                    end if;
                                END LOOP;
                            -- RAISE NOTICE '%', notes_concat;

                            -- suppression des lignes en double
                            delete from note where
                                note.id_thesaurus = theso_rec.id_thesaurus
                                               and note.identifier = notes_id.identifier
                                               and lang = lang_rec.id_lang
                                               and notetypecode = 'example';

                            -- ajout des notes concaténées
                            insert into note (id, notetypecode, id_thesaurus, id_term, id_concept,
                                              lang, lexicalvalue, created, modified, id_user, notesource, identifier)
                            values (notes_rec.id, notes_rec.notetypecode, notes_rec.id_thesaurus,
                                    notes_rec.id_term, notes_rec.id_concept,
                                    notes_rec.lang, notes_concat,
                                    notes_rec.created, notes_rec.modified,
                                    notes_rec.id_user, notes_rec.notesource, notes_rec.identifier);

                        END LOOP;



                    -- on récupère toutes les notes en double dans une langue et par concept pour historyNote
                    FOR notes_id IN (select identifier from note
                                     where
                                         id_thesaurus = theso_rec.id_thesaurus
                                       and
                                         lang = lang_rec.id_lang
                                       and notetypecode = 'historyNote'
                                       and identifier in (select id_concept from concept where id_thesaurus = theso_rec.id_thesaurus)
                                     group by identifier having count(*) > 1)
                        LOOP
                            -- historyNote
                            notes_concat := '';
                            notes_tab := ARRAY[]::character varying[];
                            --RAISE NOTICE 'idTheso : %, idNote : %, type : %', theso_rec.id_thesaurus,  notes_id.identifier, 'definition';
                            FOR notes_rec IN select * from note where identifier = notes_id.identifier
                                                                  and notetypecode = 'historyNote'
                                                                  and id_thesaurus = theso_rec.id_thesaurus
                                                                  and lang = lang_rec.id_lang
                                LOOP
                                    -- Vérifier si l'élément existe déjà dans le tableau
                                    IF NOT notes_rec.lexicalvalue = ANY(notes_tab) THEN
                                        notes_tab := array_append(notes_tab, notes_rec.lexicalvalue);
                                    end if;
                                END LOOP;

                            FOREACH notes_temp IN ARRAY notes_tab LOOP
                                    --RAISE NOTICE '%', notes_concat;
                                    if notes_concat = '' THEN
                                        notes_concat := notes_temp;
                                    else
                                        notes_concat := notes_concat ||  '</br>' || notes_temp;
                                    end if;
                                END LOOP;
                            -- RAISE NOTICE '%', notes_concat;

                            -- suppression des lignes en double
                            delete from note where
                                note.id_thesaurus = theso_rec.id_thesaurus
                                               and note.identifier = notes_id.identifier
                                               and lang = lang_rec.id_lang
                                               and notetypecode = 'historyNote';

                            -- ajout des notes concaténées
                            insert into note (id, notetypecode, id_thesaurus, id_term, id_concept,
                                              lang, lexicalvalue, created, modified, id_user, notesource, identifier)
                            values (notes_rec.id, notes_rec.notetypecode, notes_rec.id_thesaurus,
                                    notes_rec.id_term, notes_rec.id_concept,
                                    notes_rec.lang, notes_concat,
                                    notes_rec.created, notes_rec.modified,
                                    notes_rec.id_user, notes_rec.notesource, notes_rec.identifier);
                        END LOOP;


                    -- on récupère toutes les notes en double dans une langue et par concept pour scopeNote
                    FOR notes_id IN (select identifier from note
                                     where
                                         id_thesaurus = theso_rec.id_thesaurus
                                       and
                                         lang = lang_rec.id_lang
                                       and notetypecode = 'scopeNote'
                                       and identifier in (select id_concept from concept where id_thesaurus = theso_rec.id_thesaurus)
                                     group by identifier having count(*) > 1)
                        LOOP
                            -- scopeNote
                            notes_concat := '';
                            notes_tab := ARRAY[]::character varying[];
                            --RAISE NOTICE 'idTheso : %, idNote : %, type : %', theso_rec.id_thesaurus,  notes_id.identifier, 'definition';
                            FOR notes_rec IN select * from note where identifier = notes_id.identifier
                                                                  and notetypecode = 'scopeNote'
                                                                  and id_thesaurus = theso_rec.id_thesaurus
                                                                  and lang = lang_rec.id_lang
                                LOOP
                                    -- Vérifier si l'élément existe déjà dans le tableau
                                    IF NOT notes_rec.lexicalvalue = ANY(notes_tab) THEN
                                        notes_tab := array_append(notes_tab, notes_rec.lexicalvalue);
                                    end if;
                                END LOOP;

                            FOREACH notes_temp IN ARRAY notes_tab LOOP
                                    --RAISE NOTICE '%', notes_concat;
                                    if notes_concat = '' THEN
                                        notes_concat := notes_temp;
                                    else
                                        notes_concat := notes_concat ||  '</br>' || notes_temp;
                                    end if;
                                END LOOP;
                            -- RAISE NOTICE '%', notes_concat;

                            -- suppression des lignes en double
                            delete from note where
                                note.id_thesaurus = theso_rec.id_thesaurus
                                               and note.identifier = notes_id.identifier
                                               and lang = lang_rec.id_lang
                                               and notetypecode = 'scopeNote';

                            -- ajout des notes concaténées
                            insert into note (id, notetypecode, id_thesaurus, id_term, id_concept,
                                              lang, lexicalvalue, created, modified, id_user, notesource, identifier)
                            values (notes_rec.id, notes_rec.notetypecode, notes_rec.id_thesaurus,
                                    notes_rec.id_term, notes_rec.id_concept,
                                    notes_rec.lang, notes_concat,
                                    notes_rec.created, notes_rec.modified,
                                    notes_rec.id_user, notes_rec.notesource, notes_rec.identifier);
                        END LOOP;





                    -- fin de loop pour toutes les langues d'un thésaurus
                END LOOP;


            -- fin de loop pour tous les thésaurus
        END LOOP;
END;
$$;


--
-- TOC entry 394 (class 1255 OID 193657)
-- Name: opentheso_get_alignements(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_alignements(id_theso character varying, id_con character varying) RETURNS TABLE(alig_uri_target character varying, alig_id_type integer, alig_thesaurus_target character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT uri_target, alignement_id_type, thesaurus_target
        FROM alignement
        where internal_id_concept = id_con
          and internal_id_thesaurus = id_theso;
end;
$$;


--
-- TOC entry 406 (class 1255 OID 192862)
-- Name: opentheso_get_all_lang_of_theso(character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_all_lang_of_theso(id_theso character varying) RETURNS TABLE(id_lang character varying)
    LANGUAGE plpgsql
AS $$
DECLARE
    lang_rec record;
BEGIN
    return query
        select distinct lang from term where id_thesaurus = id_theso;
end;
$$;


--
-- TOC entry 419 (class 1255 OID 192863)
-- Name: opentheso_get_all_preflabel(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_all_preflabel(id_theso character varying, id_con character varying) RETURNS TABLE(term_id character varying, term_lexical_value character varying, term_lang character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT term.id_term, term.lexical_value, term.lang
        FROM term, preferred_term
        WHERE term.id_term = preferred_term.id_term
          AND term.id_thesaurus = preferred_term.id_thesaurus
          AND term.id_thesaurus = id_theso
          AND preferred_term.id_concept = id_con
        ORDER BY term.lexical_value;

end;
$$;


--
-- TOC entry 411 (class 1255 OID 192864)
-- Name: opentheso_get_alter_term(character varying, character varying, boolean); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_alter_term(id_theso character varying, id_con character varying, ishiden boolean) RETURNS TABLE(alter_term_lexical_value character varying, alter_term_source character varying, alter_term_status character varying, alter_term_lang character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT non_preferred_term.lexical_value, non_preferred_term.source, non_preferred_term.status, non_preferred_term.lang
        FROM non_preferred_term, preferred_term
        WHERE preferred_term.id_term = non_preferred_term.id_term
          AND preferred_term.id_thesaurus = non_preferred_term.id_thesaurus
          AND preferred_term.id_concept = id_con
          AND non_preferred_term.id_thesaurus = id_theso
          AND non_preferred_term.hiden = isHiden;
end;
$$;


--
-- TOC entry 358 (class 1255 OID 192865)
-- Name: opentheso_get_altlabel(character varying, character varying, character varying, boolean); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_altlabel(idtheso character varying, idconcept character varying, idlang character varying, ishiden boolean) RETURNS TABLE(idterm character varying, altlabel character varying, unique_id integer)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT non_preferred_term.id_term, non_preferred_term.lexical_value, non_preferred_term.id
        FROM non_preferred_term, preferred_term
        WHERE preferred_term.id_term = non_preferred_term.id_term
          AND preferred_term.id_thesaurus = non_preferred_term.id_thesaurus
          AND preferred_term.id_concept = idconcept
          AND non_preferred_term.id_thesaurus = idtheso
          AND non_preferred_term.lang = idlang
          AND non_preferred_term.hiden = isHiden;
end;
$$;


--
-- TOC entry 338 (class 1255 OID 193718)
-- Name: opentheso_get_altlabel_traductions(character varying, character varying, character varying, boolean); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_altlabel_traductions(idtheso character varying, idconcept character varying, idlang character varying, ishiden boolean) RETURNS TABLE(altlabel_id character varying, altlabel character varying, idlang_alt character varying, unique_id integer)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT non_preferred_term.id_term, non_preferred_term.lexical_value, non_preferred_term.lang, non_preferred_term.id
        FROM non_preferred_term, preferred_term
        WHERE preferred_term.id_term = non_preferred_term.id_term
          AND preferred_term.id_thesaurus = non_preferred_term.id_thesaurus
          AND preferred_term.id_concept = idconcept
          AND non_preferred_term.id_thesaurus = idtheso
          AND non_preferred_term.lang != idlang
          AND non_preferred_term.hiden = isHiden
        ORDER BY non_preferred_term.lang;
end;
$$;


--
-- TOC entry 349 (class 1255 OID 193716)
-- Name: opentheso_get_bt(character varying, character varying, boolean); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_bt(id_theso character varying, id_con character varying, isprivate boolean) RETURNS TABLE(relationship_id_concept character varying, relationship_role character varying, relationship_id_ark character varying, relationship_id_handle character varying, relationship_id_doi character varying)
    LANGUAGE plpgsql
AS $_$

BEGIN
    RETURN QUERY

        SELECT
            hr.id_concept2,
            hr.role,
            c.id_ark,
            c.id_handle,
            c.id_doi
        FROM
            hierarchical_relationship hr
                JOIN
            concept c
            ON hr.id_concept2 = c.id_concept
                AND hr.id_thesaurus = c.id_thesaurus
                LEFT JOIN
            concept_group_concept cgc
            ON cgc.idconcept = hr.id_concept2
                AND cgc.idthesaurus = hr.id_thesaurus
                LEFT JOIN
            concept_group cg
            ON cg.idgroup = cgc.idgroup
                AND cg.idthesaurus = cgc.idthesaurus
        WHERE
            hr.id_thesaurus = $1
          AND hr.id_concept1 = $2
          AND (
            isPrivate
                OR (NOT isPrivate AND cg.private = false)
                OR (NOT isPrivate AND cg.private IS NULL)
            )
          AND c.status != 'CA'
          AND hr.role LIKE 'BT%';
END;
$_$;


--
-- TOC entry 382 (class 1255 OID 193709)
-- Name: opentheso_get_concept(character varying, character varying, character varying, integer, integer, boolean); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_concept(idtheso character varying, idconcept character varying, idlang character varying, offset_ integer, step integer, isprivate boolean) RETURNS SETOF record
    LANGUAGE plpgsql
AS $$
DECLARE

    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    rec record;
    con record;
    theso_rec record;
    traduction_rec record;
    altlab_rec record;
    altlab_hiden_rec record;
    geo_rec record;
    group_rec record;
    note_concept_rec record;
    note_term_rec record;
    relation_rec record;
    alignement_rec record;
    img_rec record;
    vote_record record;
    message_record record;
    cadidat_record record;
    replace_rec record;
    replacedBy_rec record;
    facet_rec record;
    externalResource_rec record;
    contributor_rec record;
    preflab_selected_rec record;
    altlab_selected_rec record;
    altlab_hiden_selected_rec record;

    tmp text;
    uri text;
    local_URI text;

    prefLab_selected VARCHAR;
    altLab_selected VARCHAR;
    altLab_hiden_selected VARCHAR;

    permaLinkId VARCHAR;

    prefLab VARCHAR;
    altLab VARCHAR;
    altLab_hiden VARCHAR;
    membre text;
    definition text;
    secopeNote text;
    note text;
    historyNote text;
    example text;
    changeNote text;
    editorialNote text;
    narrower text;
    broader text;
    related text;
    exactMatch text;
    closeMatch text;
    broadMatch text;
    relatedMatch text;
    narrowMatch text;
    img text;
    creator text;
    contributor text;
    replaces text;
    replacedBy text;
    facets text;
    externalResources text;
    gpsData text;
    tmpLabel text;

BEGIN
    SELECT * INTO con FROM concept WHERE id_thesaurus = idtheso AND id_concept = idconcept AND status != 'CA';
-- Vérifiez si aucun résultat n'a été trouvé
    IF con IS NULL THEN
        RETURN QUERY
            SELECT NULL::text AS URI,
                   NULL::varchar AS resourceType,
                   NULL::text AS localUri,
                   NULL::varchar AS identifier,
                   NULL::varchar AS permalinkId,
                   NULL::varchar AS prefLabel,
                   NULL::varchar AS altLabel,
                   NULL::varchar AS hidenlabel,
                   NULL::varchar AS prefLabel_trad,
                   NULL::varchar AS altLabel_trad,
                   NULL::varchar AS hiddenLabel_trad,
                   NULL::text AS definition,
                   NULL::text AS example,
                   NULL::text AS editorialNote,
                   NULL::text AS changeNote,
                   NULL::text AS scopeNote,
                   NULL::text AS note,
                   NULL::text AS historyNote,
                   NULL::varchar AS notation,
                   NULL::text AS narrower,
                   NULL::text AS broader,
                   NULL::text AS related,
                   NULL::text AS exactMatch,
                   NULL::text AS closeMatch,
                   NULL::text AS broadMatch,
                   NULL::text AS relatedMatch,
                   NULL::text AS narrowMatch,
                   NULL::text AS gpsData,
                   NULL::text AS membre,
                   NULL::date AS created,
                   NULL::date AS modified,
                   NULL::text AS images,
                   NULL::text AS creator,
                   NULL::text AS contributor,
                   NULL::text AS replaces,
                   NULL::text AS replaced_by,
                   NULL::text AS facets,
                   NULL::text AS externalResources,
                   NULL::text AS conceptType
            WHERE FALSE;  -- Aucun enregistrement ne sera retourné
        RETURN;
    END IF;

    SELECT * INTO theso_rec FROM preferences where id_thesaurus = idtheso;

-- URI
    uri = opentheso_get_uri(theso_rec.original_uri_is_ark, con.id_ark, theso_rec.original_uri, theso_rec.original_uri_is_handle,
                            con.id_handle, theso_rec.original_uri_is_doi, con.id_doi, idconcept, idtheso, theso_rec.chemin_site);

    -- LocalUri
    local_URI = theso_rec.chemin_site || '?idc=' || idconcept || '&idt=' || idtheso;

    permaLinkId = con.id_ark;

    IF(theso_rec.original_uri_is_handle) THEN permaLinkId = con.id_handle;
    END IF;

    -- prefLab_selected
    preflab_selected = '';
    SELECT * INTO preflab_selected_rec FROM opentheso_get_conceptlabel(idtheso, idconcept, idlang);
    preflab_selected = preflab_selected_rec.libelle || sous_seperateur || preflab_selected_rec.idterm || sous_seperateur || preflab_selected_rec.unique_id;

    -- altLab_selected
    altlab_selected = '';
    FOR altlab_selected_rec IN SELECT * FROM opentheso_get_altlabel(idtheso, idconcept, idlang, false)
        LOOP
            altlab_selected = altlab_selected || altLab_selected_rec.altlabel || sous_seperateur || altLab_selected_rec.idterm || sous_seperateur || altLab_selected_rec.unique_id || seperateur;
        END LOOP;

    -- altLab_hiden_selected
    altlab_hiden_selected = '';
    FOR altlab_selected_rec IN SELECT * FROM opentheso_get_altLabel(idtheso, idconcept, idlang, true)
        LOOP
            altlab_hiden_selected = altlab_hiden_selected || altlab_selected_rec.altlabel || sous_seperateur || altLab_selected_rec.idterm || sous_seperateur || altlab_selected_rec.unique_id || seperateur;
        END LOOP;

    -- PrefLabTraduction
    preflab = '';
    FOR traduction_rec IN SELECT * FROM opentheso_get_preflabel_traductions(idtheso, idconcept, idlang)
        LOOP
            preflab = preflab || traduction_rec.term_id || sous_seperateur || traduction_rec.term_lexical_value || sous_seperateur || traduction_rec.term_lang || sous_seperateur || traduction_rec.unique_id || sous_seperateur || traduction_rec.flag_code || seperateur;
        END LOOP;

    -- altLabTraduction
    altLab = '';
    FOR altlab_rec IN SELECT * FROM opentheso_get_altLabel_traductions(idtheso, idconcept, idlang, false)
        LOOP
            altlab = altlab || altlab_rec.altlabel_id || sous_seperateur || altlab_rec.altlabel || sous_seperateur || altlab_rec.idlang_alt || sous_seperateur || altlab_rec.unique_id || seperateur;
        END LOOP;

    -- altLab hiden
    altlab_hiden = '';
    FOR altlab_hiden_rec IN SELECT * FROM opentheso_get_altLabel_traductions(idtheso, idconcept, idlang, true)
        LOOP
            altlab_hiden = altlab_hiden || altlab_hiden_rec.altlabel_id || sous_seperateur || altlab_hiden_rec.altlabel || sous_seperateur || altlab_hiden_rec.idlang_alt || sous_seperateur || altlab_hiden_rec.unique_id || seperateur;
        END LOOP;

    -- Notes
    note = '';
    example = '';
    changeNote = '';
    secopeNote = '';
    definition = '';
    historyNote = '';
    editorialNote = '';
    FOR note_concept_rec IN SELECT * FROM opentheso_get_notes(idtheso, idconcept)
        LOOP
            IF (note_concept_rec.note_notetypecode = 'note') THEN
                note = note || note_concept_rec.note_id || sous_seperateur || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || sous_seperateur || COALESCE(note_concept_rec.note_source, '') || seperateur;
            ELSIF (note_concept_rec.note_notetypecode = 'scopeNote') THEN
                secopeNote = secopeNote || note_concept_rec.note_id || sous_seperateur || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || sous_seperateur || COALESCE(note_concept_rec.note_source, '') || seperateur;
            ELSIF (note_concept_rec.note_notetypecode = 'historyNote') THEN
                historyNote = historyNote || note_concept_rec.note_id || sous_seperateur || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || sous_seperateur || COALESCE(note_concept_rec.note_source, '') || seperateur;
            ELSIF (note_concept_rec.note_notetypecode = 'definition') THEN
                definition = definition || note_concept_rec.note_id || sous_seperateur || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || sous_seperateur || COALESCE(note_concept_rec.note_source, '') || seperateur;
            ELSIF (note_concept_rec.note_notetypecode = 'example') THEN
                example = example || note_concept_rec.note_id || sous_seperateur || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || sous_seperateur || COALESCE(note_concept_rec.note_source, '') || seperateur;
            ELSIF (note_concept_rec.note_notetypecode = 'changeNote') THEN
                changeNote = changeNote || note_concept_rec.note_id || sous_seperateur || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || sous_seperateur || COALESCE(note_concept_rec.note_source, '') || seperateur;
            ELSIF (note_concept_rec.note_notetypecode = 'editorialNote') THEN
                editorialNote = editorialNote || note_concept_rec.note_id || sous_seperateur || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || sous_seperateur || COALESCE(note_concept_rec.note_source, '') || seperateur;
            END IF;
        END LOOP;

    -- Relations
    broader = '';
    FOR relation_rec IN SELECT * FROM opentheso_get_bt(idtheso, idconcept, isPrivate)
        LOOP
            tmpLabel = '';
            select libelle INTO tmpLabel from opentheso_get_conceptlabel(idtheso, relation_rec.relationship_id_concept, idLang);
            tmp = opentheso_get_uri(theso_rec.original_uri_is_ark, relation_rec.relationship_id_ark, theso_rec.original_uri,
                                    theso_rec.original_uri_is_handle, relation_rec.relationship_id_handle, theso_rec.original_uri_is_doi,
                                    relation_rec.relationship_id_doi, relation_rec.relationship_id_concept, idtheso, theso_rec.chemin_site)
                      || sous_seperateur || relation_rec.relationship_role || sous_seperateur || relation_rec.relationship_id_concept || sous_seperateur || COALESCE(tmpLabel, '') ;
            broader = broader || tmp || seperateur;
        END LOOP;

    related = '';
    FOR relation_rec IN SELECT * FROM opentheso_get_rt(idtheso, idconcept, isPrivate)
        LOOP
            tmpLabel = '';
            select libelle INTO tmpLabel from opentheso_get_conceptlabel(idtheso, relation_rec.relationship_id_concept, idLang);
            tmp = opentheso_get_uri(theso_rec.original_uri_is_ark, relation_rec.relationship_id_ark, theso_rec.original_uri,
                                    theso_rec.original_uri_is_handle, relation_rec.relationship_id_handle, theso_rec.original_uri_is_doi,
                                    relation_rec.relationship_id_doi, relation_rec.relationship_id_concept, idtheso, theso_rec.chemin_site)
                      || sous_seperateur || relation_rec.relationship_role || sous_seperateur || relation_rec.relationship_id_concept || sous_seperateur || COALESCE(tmpLabel, '') ;
            related = related || tmp || seperateur;
        END LOOP;

    narrower = '';
    FOR relation_rec IN SELECT * FROM opentheso_get_nt(idtheso, idconcept, offset_, step, isPrivate, idlang)
        LOOP
            tmpLabel = '';
            select libelle INTO tmpLabel from opentheso_get_conceptlabel(idtheso, relation_rec.relationship_id_concept, idLang);
            tmp = opentheso_get_uri(theso_rec.original_uri_is_ark, relation_rec.relationship_id_ark, theso_rec.original_uri,
                                    theso_rec.original_uri_is_handle, relation_rec.relationship_id_handle, theso_rec.original_uri_is_doi,
                                    relation_rec.relationship_id_doi, relation_rec.relationship_id_concept, idtheso, theso_rec.chemin_site)
                      || sous_seperateur || relation_rec.relationship_role || sous_seperateur || relation_rec.relationship_id_concept || sous_seperateur || COALESCE(tmpLabel, '') ;
            narrower = narrower || tmp || seperateur;
        END LOOP;

    -- Alignement
    exactMatch = '';
    closeMatch = '';
    broadMatch = '';
    relatedMatch = '';
    narrowMatch = '';
    FOR alignement_rec IN SELECT * FROM opentheso_get_alignements(idtheso, idconcept)
        LOOP
            if (alignement_rec.alig_id_type = 1) THEN
                exactMatch = exactMatch || alignement_rec.alig_uri_target  || sous_seperateur || idconcept || sous_seperateur || COALESCE(alignement_rec.alig_thesaurus_target, '') || seperateur;
            ELSEIF (alignement_rec.alig_id_type = 2) THEN
                closeMatch = closeMatch || alignement_rec.alig_uri_target || sous_seperateur || idconcept || sous_seperateur || COALESCE(alignement_rec.alig_thesaurus_target, '') || seperateur;
            ELSEIF (alignement_rec.alig_id_type = 3) THEN
                broadMatch = broadMatch || alignement_rec.alig_uri_target || sous_seperateur || idconcept || sous_seperateur || COALESCE(alignement_rec.alig_thesaurus_target, '') || seperateur;
            ELSEIF (alignement_rec.alig_id_type = 4) THEN
                relatedMatch = relatedMatch || alignement_rec.alig_uri_target || sous_seperateur || idconcept || sous_seperateur || COALESCE(alignement_rec.alig_thesaurus_target, '') || seperateur;
            ELSEIF (alignement_rec.alig_id_type = 5) THEN
                narrowMatch = narrowMatch || alignement_rec.alig_uri_target || sous_seperateur || idconcept || sous_seperateur || COALESCE(alignement_rec.alig_thesaurus_target, '') || seperateur;
            END IF;
        END LOOP;

    -- geo:alt && geo:long
    gpsData = '';
    FOR geo_rec IN SELECT * FROM opentheso_get_gps(idtheso, idconcept)
        LOOP
            gpsData = gpsData || geo_rec.gps_latitude || sous_seperateur || geo_rec.gps_longitude || sous_seperateur || COALESCE(geo_rec.pos, 0) || seperateur;
        END LOOP;

    -- membre
    membre = '';
    FOR group_rec IN SELECT * FROM opentheso_get_groups(idtheso, idconcept)
        LOOP
            tmpLabel = '';
            select libelle INTO tmpLabel from opentheso_get_grouplabel(idtheso, group_rec.group_id, idLang);

            IF (theso_rec.original_uri_is_ark = true AND group_rec.group_id_ark IS NOT NULL  AND group_rec.group_id_ark != '') THEN
                membre = membre || theso_rec.original_uri || '/' || group_rec.group_id_ark || sous_seperateur || group_rec.group_id || sous_seperateur || COALESCE(tmpLabel, '') || seperateur;
            ELSIF (theso_rec.original_uri_is_ark = true AND (group_rec.group_id_ark IS NULL OR group_rec.group_id_ark = '')) THEN
                membre = membre || theso_rec.chemin_site || '?idg=' || group_rec.group_id || '&idt=' || idtheso || sous_seperateur || group_rec.group_id || sous_seperateur || COALESCE(tmpLabel, '') || seperateur;
            ELSIF (group_rec.group_id_handle IS NOT NULL AND group_rec.group_id_handle != '') THEN
                membre = membre || 'https://hdl.handle.net/' || group_rec.group_id_handle || sous_seperateur || group_rec.group_id || sous_seperateur || COALESCE(tmpLabel, '') || seperateur;
            ELSIF (theso_rec.original_uri IS NOT NULL AND theso_rec.original_uri != '') THEN
                membre = membre || theso_rec.original_uri || '/?idg=' || group_rec.group_id || '&idt=' || idtheso || sous_seperateur || group_rec.group_id || sous_seperateur || COALESCE(tmpLabel, '') || seperateur;
            ELSE
                membre = membre || theso_rec.chemin_site || '?idc=' || group_rec.group_id || '&idt=' || idtheso || sous_seperateur || group_rec.group_id || sous_seperateur || COALESCE(tmpLabel, '') || seperateur;
            END IF;
        END LOOP;

    -- Images
    img = '';
    FOR img_rec IN SELECT * FROM opentheso_get_images(idtheso, idconcept)
        LOOP
            img = img || img_rec.name || sous_seperateur || img_rec.copyright || sous_seperateur || img_rec.url || sous_seperateur || COALESCE(img_rec.creator, '') || seperateur;
        END LOOP;

    -- Agent DcTerms
    creator = '';
    contributor = '';
    SELECT value INTO creator FROM concept_dcterms WHERE id_concept = con.id_concept and id_thesaurus = con.id_thesaurus and name = 'creator';

    FOR contributor_rec IN SELECT value
                           FROM concept_dcterms
                           WHERE id_concept = con.id_concept
                             AND id_thesaurus = con.id_thesaurus
                             AND name = 'contributor'
        LOOP
            IF (contributor != '') THEN
                contributor = contributor || seperateur;
            END IF;
            contributor = contributor || contributor_rec.value;
        END LOOP;

    replaces = '';
    FOR replace_rec IN SELECT id_concept1, id_ark, id_handle, id_doi
                       FROM concept_replacedby, concept
                       WHERE concept.id_concept = concept_replacedby.id_concept1
                         AND concept.id_thesaurus = concept_replacedby.id_thesaurus
                         AND concept_replacedby.id_concept2 = idconcept
                         AND concept_replacedby.id_thesaurus = idtheso
        LOOP
            tmpLabel = '';
            select libelle INTO tmpLabel from opentheso_get_conceptlabel(idtheso, replace_rec.id_concept1, idLang);
            replaces = replaces || opentheso_get_uri(theso_rec.original_uri_is_ark, replace_rec.id_ark, theso_rec.original_uri,
                                                     theso_rec.original_uri_is_handle, replace_rec.id_handle, theso_rec.original_uri_is_doi,
                                                     replace_rec.id_doi, replace_rec.id_concept1, idtheso, theso_rec.chemin_site) || sous_seperateur || replace_rec.id_concept1 || sous_seperateur || tmpLabel || seperateur;
        END LOOP;

    replacedBy = '';
    FOR replacedBy_rec IN SELECT id_concept2, id_ark, id_handle, id_doi
                          FROM concept_replacedby, concept
                          WHERE concept.id_concept = concept_replacedby.id_concept2
                            AND concept.id_thesaurus = concept_replacedby.id_thesaurus
                            AND concept_replacedby.id_concept1 = idconcept
                            AND concept_replacedby.id_thesaurus = idtheso
        LOOP
            tmpLabel = '';
            select libelle INTO tmpLabel from opentheso_get_conceptlabel(idtheso, replacedBy_rec.id_concept2, idLang);
            replacedBy = replacedBy || opentheso_get_uri(theso_rec.original_uri_is_ark, replacedBy_rec.id_ark, theso_rec.original_uri,
                                                         theso_rec.original_uri_is_handle, replacedBy_rec.id_handle, theso_rec.original_uri_is_doi,
                                                         replacedBy_rec.id_doi, replacedBy_rec.id_concept2, idtheso, theso_rec.chemin_site) || sous_seperateur || replacedBy_rec.id_concept2 || sous_seperateur || tmpLabel || seperateur;
        END LOOP;

    facets = '';
    FOR facet_rec IN SELECT thesaurus_array.id_facet
                     FROM thesaurus_array
                     WHERE thesaurus_array.id_thesaurus = idtheso
                       AND thesaurus_array.id_concept_parent = idconcept
        LOOP
            tmpLabel = '';
            select libelle INTO tmpLabel from opentheso_get_labelfacet(idtheso, facet_rec.id_facet, idLang);
            facets = facets || facet_rec.id_facet || sous_seperateur || tmpLabel || seperateur;
        END LOOP;

    externalResources = '';
    FOR externalResource_rec IN SELECT external_resources.external_uri, external_resources.id_concept, external_resources.description
                                FROM external_resources
                                WHERE external_resources.id_thesaurus = idtheso
                                  AND external_resources.id_concept = idconcept
        LOOP
            externalResources = externalResources || externalResource_rec.external_uri || sous_seperateur || externalResource_rec.id_concept || sous_seperateur || COALESCE(externalResource_rec.description, '') || seperateur;
        END LOOP;

    return query
        SELECT 	uri, con.status, local_URI, idconcept, permaLinkId, prefLab_selected, altLab_selected, altLab_hiden_selected, prefLab, altLab, altLab_hiden, definition, example,
                  editorialNote, changeNote, secopeNote, note, historyNote, con.notation, narrower, broader, related, exactMatch, closeMatch,
                  broadMatch, relatedMatch, narrowMatch, gpsData, membre, con.created::date, con.modified::date,
                  img, creator, contributor, replaces, replacedBy, facets, externalResources, con.concept_type;

END;
$$;


--
-- TOC entry 429 (class 1255 OID 193756)
-- Name: opentheso_get_concept_son(character varying, character varying, boolean); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_concept_son(id_theso character varying, id_bt character varying, private boolean) RETURNS TABLE(notation character varying, status character varying, idconcept2 character varying)
    LANGUAGE plpgsql
AS $$
BEGIN
    IF private THEN RETURN QUERY
        SELECT c.notation, c.status, hr.id_concept2
        FROM hierarchical_relationship hr INNER JOIN concept c ON c.id_thesaurus = hr.id_thesaurus AND c.id_concept = hr.id_concept2 AND c.status != 'CA'
                                          LEFT JOIN concept_group_concept cgc ON c.id_concept = cgc.idconcept
                                          LEFT JOIN concept_group cg ON cgc.idgroup = cg.idgroup
        WHERE hr.id_thesaurus = id_theso
          AND hr.id_concept1 = id_bt
          AND hr.role LIKE 'NT%'
          AND id_concept2 NOT IN (SELECT id_concept
                                  FROM concept_facet, thesaurus_array
                                  WHERE concept_facet.id_facet = thesaurus_array.id_facet
                                    AND concept_facet.id_thesaurus = thesaurus_array.id_thesaurus
                                    AND thesaurus_array.id_concept_parent = id_bt
                                    AND thesaurus_array.id_thesaurus = id_theso)
        GROUP BY c.notation, c.status, hr.id_concept2, c.id_ark, c.id_handle, c.id_doi
        HAVING BOOL_OR(cg.private IS NULL OR cg.private = false)
        ORDER BY c.notation ASC;
    ELSE RETURN QUERY
        SELECT concept.notation, concept.status, hierarchical_relationship.id_concept2
        FROM hierarchical_relationship
                 INNER JOIN concept ON concept.id_thesaurus = hierarchical_relationship.id_thesaurus
            AND concept.id_concept = hierarchical_relationship.id_concept2
            AND concept.status != 'CA'
        WHERE hierarchical_relationship.id_thesaurus = id_theso
          AND id_concept1 = id_bt
          AND role LIKE 'NT%'
          AND id_concept2 NOT IN (SELECT id_concept
                                  FROM concept_facet, thesaurus_array
                                  WHERE concept_facet.id_facet = thesaurus_array.id_facet
                                    AND concept_facet.id_thesaurus = thesaurus_array.id_thesaurus
                                    AND thesaurus_array.id_concept_parent = id_bt
                                    AND thesaurus_array.id_thesaurus = id_theso)
        ORDER BY concept.notation ASC;
    END IF;
END;
$$;


--
-- TOC entry 434 (class 1255 OID 192870)
-- Name: opentheso_get_conceptlabel(character varying, character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_conceptlabel(id_theso character varying, id_con character varying, id_lang character varying) RETURNS TABLE(idterm character varying, libelle character varying, unique_id integer)
    LANGUAGE plpgsql
AS $$
begin
    return query
        select term.id_term, term.lexical_value, term.id from term, preferred_term where
            preferred_term.id_term = term.id_term AND
            preferred_term.id_thesaurus = term.id_thesaurus
                                                                                     and term.id_thesaurus = id_theso
                                                                                     and preferred_term.id_concept = id_con
                                                                                     and term.lang = id_lang;
end;
$$;


--
-- TOC entry 417 (class 1255 OID 193698)
-- Name: opentheso_get_concepts(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_concepts(id_theso character varying, path character varying) RETURNS SETOF record
    LANGUAGE plpgsql
AS $$
DECLARE

    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    rec record;
    con record;
    theso_rec record;
    traduction_rec record;
    altLab_rec record;
    altLab_hiden_rec record;
    geo_rec record;
    group_rec record;
    note_concept_rec record;
    note_term_rec record;
    relation_rec record;
    alignement_rec record;
    img_rec record;
    vote_record record;
    message_record record;
    cadidat_record record;
    replace_rec record;
    replacedBy_rec record;
    facet_rec record;
    externalResource_rec record;
    contributor_rec record;

    tmp text;
    uri text;
    local_URI text;
    prefLab VARCHAR;
    altLab VARCHAR;
    altLab_hiden VARCHAR;
    membre text;
    definition text;
    secopeNote text;
    note text;
    historyNote text;
    example text;
    changeNote text;
    editorialNote text;
    narrower text;
    broader text;
    related text;
    exactMatch text;
    closeMatch text;
    broadMatch text;
    relatedMatch text;
    narrowMatch text;
    img text;
    creator text;
    contributor text;
    replaces text;
    replacedBy text;
    facets text;
    externalResources text;
    gpsData text;
BEGIN

    SELECT * INTO theso_rec FROM preferences where id_thesaurus = id_theso;

    FOR con IN SELECT * FROM concept WHERE id_thesaurus = id_theso AND status != 'CA'
        LOOP
            -- URI
            uri = opentheso_get_uri(theso_rec.original_uri_is_ark, con.id_ark, theso_rec.original_uri, theso_rec.original_uri_is_handle,
                                    con.id_handle, theso_rec.original_uri_is_doi, con.id_doi, con.id_concept, id_theso, path);

            -- LocalUri
            local_URI = path || '/?idc=' || con.id_concept || '&idt=' || id_theso;

            -- PrefLab
            prefLab = '';
            FOR traduction_rec IN SELECT * FROM opentheso_get_all_preflabel(id_theso, con.id_concept)
                LOOP
                    prefLab = prefLab || traduction_rec.term_lexical_value || sous_seperateur || traduction_rec.term_lang || seperateur;
                END LOOP;

            -- altLab
            altLab = '';
            FOR altLab_rec IN SELECT * FROM opentheso_get_alter_term(id_theso, con.id_concept, false)
                LOOP
                    altLab = altLab || altLab_rec.alter_term_lexical_value || sous_seperateur || altLab_rec.alter_term_lang || seperateur;
                END LOOP;

            -- altLab hiden
            altLab_hiden = '';
            FOR altLab_hiden_rec IN SELECT * FROM opentheso_get_alter_term(id_theso, con.id_concept, true)
                LOOP
                    altLab_hiden = altLab_hiden || altLab_hiden_rec.alter_term_lexical_value || sous_seperateur || altLab_hiden_rec.alter_term_lang || seperateur;
                END LOOP;

            -- Notes
            note = '';
            example = '';
            changeNote = '';
            secopeNote = '';
            definition = '';
            historyNote = '';
            editorialNote = '';
            FOR note_concept_rec IN SELECT * FROM opentheso_get_notes(id_theso, con.id_concept)
                LOOP
                    IF (note_concept_rec.note_notetypecode = 'note') THEN
                        note = note || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'scopeNote') THEN
                        secopeNote = secopeNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'historyNote') THEN
                        historyNote = historyNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'definition') THEN
                        definition = definition || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'example') THEN
                        example = example || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'changeNote') THEN
                        changeNote = changeNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'editorialNote') THEN
                        editorialNote = editorialNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    END IF;
                END LOOP;

            -- Narrower
            narrower = '';
            broader = '';
            related = '';
            FOR relation_rec IN SELECT * FROM opentheso_get_relations(id_theso, con.id_concept)
                LOOP
                    tmp = opentheso_get_uri(theso_rec.original_uri_is_ark, relation_rec.relationship_id_ark, theso_rec.original_uri,
                                            theso_rec.original_uri_is_handle, relation_rec.relationship_id_handle, theso_rec.original_uri_is_doi,
                                            relation_rec.relationship_id_doi, relation_rec.relationship_id_concept, id_theso, path)
                              || sous_seperateur || relation_rec.relationship_role || sous_seperateur || relation_rec.relationship_id_concept || sous_seperateur ;

                    IF (relation_rec.relationship_role = 'NT' OR relation_rec.relationship_role = 'NTP' OR relation_rec.relationship_role = 'NTI'
                        OR relation_rec.relationship_role = 'NTG') THEN
                        narrower = narrower || tmp || seperateur;
                    ELSIF (relation_rec.relationship_role = 'BT' OR relation_rec.relationship_role = 'BTP' OR relation_rec.relationship_role = 'BTI'
                        OR relation_rec.relationship_role = 'BTG') THEN
                        broader = broader || tmp || seperateur;
                    ELSIF (relation_rec.relationship_role = 'RT' OR relation_rec.relationship_role = 'RHP' OR relation_rec.relationship_role = 'RPO') THEN
                        related = related || tmp || seperateur;
                    END IF;
                END LOOP;

            -- Alignement
            exactMatch = '';
            closeMatch = '';
            broadMatch = '';
            relatedMatch = '';
            narrowMatch = '';
            FOR alignement_rec IN SELECT * FROM opentheso_get_alignements(id_theso, con.id_concept)
                LOOP
                    if (alignement_rec.alig_id_type = 1) THEN
                        exactMatch = exactMatch || alignement_rec.alig_uri_target || seperateur;
                    ELSEIF (alignement_rec.alig_id_type = 2) THEN
                        closeMatch = closeMatch || alignement_rec.alig_uri_target || seperateur;
                    ELSEIF (alignement_rec.alig_id_type = 3) THEN
                        broadMatch = broadMatch || alignement_rec.alig_uri_target || seperateur;
                    ELSEIF (alignement_rec.alig_id_type = 4) THEN
                        relatedMatch = relatedMatch || alignement_rec.alig_uri_target || seperateur;
                    ELSEIF (alignement_rec.alig_id_type = 5) THEN
                        narrowMatch = narrowMatch || alignement_rec.alig_uri_target || seperateur;
                    END IF;
                END LOOP;

            -- geo:alt && geo:long
            gpsData = '';
            FOR geo_rec IN SELECT * FROM opentheso_get_gps(id_theso, con.id_concept)
                LOOP
                    gpsData = gpsData || geo_rec.gps_latitude || sous_seperateur || geo_rec.gps_longitude || seperateur;
                END LOOP;

            -- membre
            membre = '';
            FOR group_rec IN SELECT * FROM opentheso_get_groups(id_theso, con.id_concept)
                LOOP
                    IF (theso_rec.original_uri_is_ark = true AND group_rec.group_id_ark IS NOT NULL  AND group_rec.group_id_ark != '') THEN
                        membre = membre || theso_rec.original_uri || '/' || group_rec.group_id_ark || seperateur;
                    ELSIF (theso_rec.original_uri_is_ark = true AND (group_rec.group_id_ark IS NULL OR group_rec.group_id_ark = '')) THEN
                        membre = membre || path || '/?idg=' || group_rec.group_id || '&idt=' || id_theso || seperateur;
                    ELSIF (group_rec.group_id_handle IS NOT NULL AND group_rec.group_id_handle != '') THEN
                        membre = membre || 'https://hdl.handle.net/' || group_rec.group_id_handle || seperateur;
                    ELSIF (theso_rec.original_uri IS NOT NULL AND theso_rec.original_uri != '') THEN
                        membre = membre || theso_rec.original_uri || '/?idg=' || group_rec.group_id || '&idt=' || id_theso || seperateur;
                    ELSE
                        membre = membre || path || '/?idc=' || group_rec.group_id || '&idt=' || id_theso || seperateur;
                    END IF;
                END LOOP;

            -- Images
            img = '';
            FOR img_rec IN SELECT * FROM opentheso_get_images(id_theso, con.id_concept)
                LOOP
                    img = img || img_rec.name || sous_seperateur || img_rec.copyright || sous_seperateur || img_rec.url || sous_seperateur || COALESCE(img_rec.creator, '') || seperateur;
                END LOOP;

            -- Agent DcTerms
            creator = '';
            contributor = '';
            SELECT value INTO creator FROM concept_dcterms WHERE id_concept = con.id_concept and id_thesaurus = con.id_thesaurus and name = 'creator';

            FOR contributor_rec IN SELECT value
                                   FROM concept_dcterms
                                   WHERE id_concept = con.id_concept
                                     AND id_thesaurus = con.id_thesaurus
                                     AND name = 'contributor'
                LOOP
                    IF (contributor != '') THEN
                        contributor = contributor || seperateur;
                    END IF;
                    contributor = contributor || contributor_rec.value;
                END LOOP;

            replaces = '';
            FOR replace_rec IN SELECT id_concept1, id_ark, id_handle, id_doi
                               FROM concept_replacedby, concept
                               WHERE concept.id_concept = concept_replacedby.id_concept1
                                 AND concept.id_thesaurus = concept_replacedby.id_thesaurus
                                 AND concept_replacedby.id_concept2 = con.id_concept
                                 AND concept_replacedby.id_thesaurus = id_theso
                LOOP
                    replaces = replaces || opentheso_get_uri(theso_rec.original_uri_is_ark, replace_rec.id_ark, theso_rec.original_uri,
                                                             theso_rec.original_uri_is_handle, replace_rec.id_handle, theso_rec.original_uri_is_doi,
                                                             replace_rec.id_doi, replace_rec.id_concept1, id_theso, path) || seperateur;
                END LOOP;

            replacedBy = '';
            FOR replacedBy_rec IN SELECT id_concept2, id_ark, id_handle, id_doi
                                  FROM concept_replacedby, concept
                                  WHERE concept.id_concept = concept_replacedby.id_concept2
                                    AND concept.id_thesaurus = concept_replacedby.id_thesaurus
                                    AND concept_replacedby.id_concept1 = con.id_concept
                                    AND concept_replacedby.id_thesaurus = id_theso
                LOOP
                    replacedBy = replacedBy || opentheso_get_uri(theso_rec.original_uri_is_ark, replacedBy_rec.id_ark, theso_rec.original_uri,
                                                                 theso_rec.original_uri_is_handle, replacedBy_rec.id_handle, theso_rec.original_uri_is_doi,
                                                                 replacedBy_rec.id_doi, replacedBy_rec.id_concept2, id_theso, path) || seperateur;
                END LOOP;

            facets = '';
            FOR facet_rec IN SELECT thesaurus_array.id_facet
                             FROM thesaurus_array
                             WHERE thesaurus_array.id_thesaurus = id_theso
                               AND thesaurus_array.id_concept_parent = con.id_concept
                LOOP
                    facets = facets || facet_rec.id_facet || seperateur;
                END LOOP;

            externalResources = '';
            FOR externalResource_rec IN SELECT external_resources.external_uri
                                        FROM external_resources
                                        WHERE external_resources.id_thesaurus = id_theso
                                          AND external_resources.id_concept = con.id_concept
                LOOP
                    externalResources = externalResources || externalResource_rec.external_uri || seperateur;
                END LOOP;

            SELECT 	uri, con.status, local_URI, con.id_concept, con.id_ark, prefLab, altLab, altLab_hiden, definition, example,
                      editorialNote, changeNote, secopeNote, note, historyNote, con.notation, narrower, broader, related, exactMatch, closeMatch,
                      broadMatch, relatedMatch, narrowMatch, gpsData, membre, con.created, con.modified,
                      img, creator, contributor, replaces, replacedBy, facets, externalResources INTO rec;

            RETURN NEXT rec;
        END LOOP;
END;
$$;


--
-- TOC entry 403 (class 1255 OID 193677)
-- Name: opentheso_get_concepts_by_group(character varying, character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_concepts_by_group(id_theso character varying, path character varying, id_group character varying) RETURNS SETOF record
    LANGUAGE plpgsql
AS $$
DECLARE

    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    rec record;
    con record;
    theso_rec record;
    traduction_rec record;
    altLab_rec record;
    altLab_hiden_rec record;
    geo_rec record;
    group_rec record;
    note_concept_rec record;
    note_term_rec record;
    relation_rec record;
    alignement_rec record;
    img_rec record;
    vote_record record;
    message_record record;
    cadidat_record record;
    replace_rec record;
    replacedBy_rec record;
    facet_rec record;
    externalResource_rec record;
    contributor_rec record;

    tmp text;
    uri text;
    local_URI text;
    prefLab VARCHAR;
    altLab VARCHAR;
    altLab_hiden VARCHAR;
    membre text;
    definition text;
    secopeNote text;
    note text;
    historyNote text;
    example text;
    changeNote text;
    editorialNote text;
    narrower text;
    broader text;
    related text;
    exactMatch text;
    closeMatch text;
    broadMatch text;
    relatedMatch text;
    narrowMatch text;
    img text;
    creator text;
    contributor text;
    replacedBy text;
    replaces text;
    facets text;
    externalResources text;
    gpsData text;

BEGIN

    SELECT * INTO theso_rec FROM preferences where id_thesaurus = id_theso;

    FOR con IN SELECT concept.* FROM concept, concept_group_concept WHERE concept.id_concept = concept_group_concept.idconcept
                                                                      AND concept.id_thesaurus = concept_group_concept.idthesaurus AND concept.id_thesaurus = id_theso
                                                                      AND concept_group_concept.idgroup = id_group AND concept.status != 'CA'
        LOOP
            -- URI
            uri = opentheso_get_uri(theso_rec.original_uri_is_ark, con.id_ark, theso_rec.original_uri, theso_rec.original_uri_is_handle,
                                    con.id_handle, theso_rec.original_uri_is_doi, con.id_doi, con.id_concept, id_theso, path);

-- LocalUri
            local_URI = path || '/?idc=' || con.id_concept || '&idt=' || id_theso;
            prefLab = '';

            -- PrefLab
            FOR traduction_rec IN SELECT * FROM opentheso_get_all_preflabel(id_theso, con.id_concept)
                LOOP
                    prefLab = prefLab || traduction_rec.term_lexical_value || sous_seperateur || traduction_rec.term_lang || seperateur;
                END LOOP;

            -- altLab
            altLab = '';
            FOR altLab_rec IN SELECT * FROM opentheso_get_alter_term(id_theso, con.id_concept, false)
                LOOP
                    altLab = altLab || altLab_rec.alter_term_lexical_value || sous_seperateur || altLab_rec.alter_term_lang || seperateur;
                END LOOP;

            -- altLab hiden
            altLab_hiden = '';
            FOR altLab_hiden_rec IN SELECT * FROM opentheso_get_alter_term(id_theso, con.id_concept, true)
                LOOP
                    altLab_hiden = altLab_hiden || altLab_hiden_rec.alter_term_lexical_value || sous_seperateur || altLab_hiden_rec.alter_term_lang || seperateur;
                END LOOP;

            -- Notes
            note = '';
            example = '';
            changeNote = '';
            secopeNote = '';
            definition = '';
            historyNote = '';
            editorialNote = '';
            FOR note_concept_rec IN SELECT * FROM opentheso_get_notes(id_theso, con.id_concept)
                LOOP
                    IF (note_concept_rec.note_notetypecode = 'note') THEN
                        note = note || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'scopeNote') THEN
                        secopeNote = secopeNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'historyNote') THEN
                        historyNote = historyNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'definition') THEN
                        definition = definition || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'example') THEN
                        example = example || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'changeNote') THEN
                        changeNote = changeNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'editorialNote') THEN
                        editorialNote = editorialNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    END IF;
                END LOOP;

            -- Narrower
            narrower = '';
            broader = '';
            related = '';
            FOR relation_rec IN SELECT * FROM opentheso_get_relations(id_theso, con.id_concept)
                LOOP
                    tmp = opentheso_get_uri(theso_rec.original_uri_is_ark, relation_rec.relationship_id_ark, theso_rec.original_uri,
                                            theso_rec.original_uri_is_handle, relation_rec.relationship_id_handle, theso_rec.original_uri_is_doi,
                                            relation_rec.relationship_id_doi, relation_rec.relationship_id_concept, id_theso, path)
                              || sous_seperateur || relation_rec.relationship_role || sous_seperateur || relation_rec.relationship_id_concept || sous_seperateur ;

                    IF (relation_rec.relationship_role = 'NT' OR relation_rec.relationship_role = 'NTP' OR relation_rec.relationship_role = 'NTI'
                        OR relation_rec.relationship_role = 'NTG') THEN
                        narrower = narrower || tmp || seperateur;
                    ELSIF (relation_rec.relationship_role = 'BT' OR relation_rec.relationship_role = 'BTP' OR relation_rec.relationship_role = 'BTI'
                        OR relation_rec.relationship_role = 'BTG') THEN
                        broader = broader || tmp || seperateur;
                    ELSIF (relation_rec.relationship_role = 'RT' OR relation_rec.relationship_role = 'RHP' OR relation_rec.relationship_role = 'RPO') THEN
                        related = related || tmp || seperateur;
                    END IF;
                END LOOP;

            -- Alignement
            exactMatch = '';
            closeMatch = '';
            broadMatch = '';
            relatedMatch = '';
            narrowMatch = '';
            FOR alignement_rec IN SELECT * FROM opentheso_get_alignements(id_theso, con.id_concept)
                LOOP
                    if (alignement_rec.alig_id_type = 1) THEN
                        exactMatch = exactMatch || alignement_rec.alig_uri_target || seperateur;
                    ELSEIF (alignement_rec.alig_id_type = 2) THEN
                        closeMatch = closeMatch || alignement_rec.alig_uri_target || seperateur;
                    ELSEIF (alignement_rec.alig_id_type = 3) THEN
                        broadMatch = broadMatch || alignement_rec.alig_uri_target || seperateur;
                    ELSEIF (alignement_rec.alig_id_type = 4) THEN
                        relatedMatch = relatedMatch || alignement_rec.alig_uri_target || seperateur;
                    ELSEIF (alignement_rec.alig_id_type = 5) THEN
                        narrowMatch = narrowMatch || alignement_rec.alig_uri_target || seperateur;
                    END IF;
                END LOOP;

            -- geo:alt && geo:long
            gpsData = '';
            FOR geo_rec IN SELECT * FROM opentheso_get_gps(id_theso, con.id_concept)
                LOOP
                    gpsData = gpsData || geo_rec.gps_latitude || sous_seperateur || geo_rec.gps_longitude || seperateur;
                END LOOP;

            -- membre
            membre = '';
            FOR group_rec IN SELECT * FROM opentheso_get_groups(id_theso, con.id_concept)
                LOOP
                    IF (theso_rec.original_uri_is_ark = true AND group_rec.group_id_ark IS NOT NULL  AND group_rec.group_id_ark != '') THEN
                        membre = membre || theso_rec.original_uri || '/' || group_rec.group_id_ark || seperateur;
                    ELSIF (theso_rec.original_uri_is_ark = true AND (group_rec.group_id_ark IS NULL OR group_rec.group_id_ark = '')) THEN
                        membre = membre || path || '/?idg=' || group_rec.group_id || '&idt=' || id_theso || seperateur;
                    ELSIF (group_rec.group_id_handle IS NOT NULL) THEN
                        membre = membre || 'https://hdl.handle.net/' || group_rec.group_id_handle || seperateur;
                    ELSIF (theso_rec.original_uri IS NOT NULL) THEN
                        membre = membre || theso_rec.original_uri || '/?idg=' || group_rec.group_id || '&idt=' || id_theso || seperateur;
                    ELSE
                        membre = membre || path || '/?idg=' || group_rec.group_id || '&idt=' || id_theso || seperateur;
                    END IF;
                END LOOP;

            -- Images
            img = '';
            FOR img_rec IN SELECT * FROM opentheso_get_images(id_theso, con.id_concept)
                LOOP
                    img = img || img_rec.name || sous_seperateur || img_rec.copyright || sous_seperateur || img_rec.url || sous_seperateur || COALESCE(img_rec.creator, '') || seperateur;
                END LOOP;

            -- Agent DcTerms
            creator = '';
            contributor = '';
            SELECT value INTO creator FROM concept_dcterms WHERE id_concept = con.id_concept and id_thesaurus = con.id_thesaurus and name = 'creator';

            FOR contributor_rec IN SELECT value
                                   FROM concept_dcterms
                                   WHERE id_concept = con.id_concept
                                     AND id_thesaurus = con.id_thesaurus
                                     AND name = 'contributor'
                LOOP
                    IF (contributor != '') THEN
                        contributor = contributor || seperateur;
                    END IF;
                    contributor = contributor || contributor_rec.value;
                END LOOP;

            replaces = '';
            FOR replace_rec IN SELECT id_concept1, id_ark, id_handle, id_doi
                               FROM concept_replacedby, concept
                               WHERE concept.id_concept = concept_replacedby.id_concept1
                                 AND concept.id_thesaurus = concept_replacedby.id_thesaurus
                                 AND concept_replacedby.id_concept1 = con.id_concept
                                 AND concept_replacedby.id_thesaurus = id_theso
                LOOP
                    replaces = replaces || opentheso_get_uri(theso_rec.original_uri_is_ark, replace_rec.id_ark, theso_rec.original_uri,
                                                             theso_rec.original_uri_is_handle, replace_rec.id_handle, theso_rec.original_uri_is_doi,
                                                             replace_rec.id_doi, replace_rec.id_concept1, id_theso, path) || seperateur;
                END LOOP;

            replacedBy = '';
            FOR replacedBy_rec IN SELECT id_concept2, id_ark, id_handle, id_doi
                                  FROM concept_replacedby, concept
                                  WHERE concept.id_concept = concept_replacedby.id_concept2
                                    AND concept.id_thesaurus = concept_replacedby.id_thesaurus
                                    AND concept_replacedby.id_concept2 = con.id_concept
                                    AND concept_replacedby.id_thesaurus = id_theso
                LOOP
                    replacedBy = replacedBy || opentheso_get_uri(theso_rec.original_uri_is_ark, replacedBy_rec.id_ark, theso_rec.original_uri,
                                                                 theso_rec.original_uri_is_handle, replacedBy_rec.id_handle, theso_rec.original_uri_is_doi,
                                                                 replacedBy_rec.id_doi, replacedBy_rec.id_concept2, id_theso, path) || seperateur;
                END LOOP;

            facets = '';
            FOR facet_rec IN SELECT thesaurus_array.id_facet
                             FROM thesaurus_array
                             WHERE thesaurus_array.id_thesaurus = id_theso
                               AND thesaurus_array.id_concept_parent = con.id_concept
                LOOP
                    facets = facets || facet_rec.id_facet || seperateur;
                END LOOP;

            externalResources = '';
            FOR externalResource_rec IN SELECT external_resources.external_uri
                                        FROM external_resources
                                        WHERE external_resources.id_thesaurus = id_theso
                                          AND external_resources.id_concept = con.id_concept
                LOOP
                    externalResources = externalResources || externalResource_rec.external_uri || seperateur;
                END LOOP;

            SELECT 	uri, con.status, local_URI, con.id_concept, con.id_ark, prefLab, altLab, altLab_hiden, definition, example,
                      editorialNote, changeNote, secopeNote, note, historyNote, con.notation, narrower, broader, related, exactMatch, closeMatch,
                      broadMatch, relatedMatch, narrowMatch, gpsData, membre, con.created, con.modified, img,
                      creator, contributor, replaces, replacedBy, facets, externalResources INTO rec;

            RETURN NEXT rec;
        END LOOP;
END;
$$;


--
-- TOC entry 354 (class 1255 OID 192875)
-- Name: opentheso_get_definitions(character varying, character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_definitions(idtheso character varying, idconcept character varying, idlang character varying) RETURNS TABLE(definition character varying, unique_id integer)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT note.lexicalvalue, note.id
        FROM note
        WHERE
            note.notetypecode = 'definition'
          AND note.identifier = idconcept
          AND note.id_thesaurus = idtheso
          AND note.lang = idlang;
end;
$$;


--
-- TOC entry 404 (class 1255 OID 193714)
-- Name: opentheso_get_facets_of_concept(character varying, character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_facets_of_concept(id_theso character varying, id_con character varying, id_lang character varying) RETURNS SETOF record
    LANGUAGE plpgsql
AS $$
DECLARE
    rec record;
    facet_rec record;

    libelle character varying;
    have_members boolean;

BEGIN
    FOR facet_rec IN
        SELECT id_facet
        FROM thesaurus_array ta
        WHERE id_thesaurus = id_theso
          AND (ta.id_concept_parent = id_con
            OR ta.id_concept_parent = (SELECT id_ark FROM concept WHERE id_concept = id_con AND id_thesaurus = id_theso))
        LOOP
            libelle = '';
            SELECT opentheso_get_labelfacet(id_theso, facet_rec.id_facet, id_lang) INTO libelle;

            SELECT opentheso_isfacet_hasmembers(id_theso, facet_rec.id_facet) INTO have_members;

            SELECT facet_rec.id_facet, libelle, have_members INTO rec;

            RETURN NEXT rec;
        END LOOP;
END;
$$;


--
-- TOC entry 418 (class 1255 OID 192877)
-- Name: opentheso_get_facettes(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_facettes(id_theso character varying, path character varying) RETURNS SETOF record
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';
    rec record;
    facet_rec record;
    theso_rec record;
    concept_rec record;
    note_concept_rec record;

    uri_membre VARCHAR;
    id_ark VARCHAR;
    id_handle VARCHAR;
    uri_value VARCHAR;

    definition text;
    secopeNote text;
    note text;
    historyNote text;
    example text;
    changeNote text;
    editorialNote text;
BEGIN

    SELECT * INTO theso_rec FROM preferences where id_thesaurus = id_theso;

    FOR facet_rec IN SELECT node_label.*, thesaurus_array.id_concept_parent
                     FROM node_label, thesaurus_array
                     WHERE node_label.id_thesaurus = thesaurus_array.id_thesaurus
                       AND node_label.id_facet = thesaurus_array.id_facet
                       AND node_label.id_thesaurus = id_theso
        LOOP

            SELECT * INTO concept_rec FROM concept WHERE id_thesaurus = id_theso AND id_concept = facet_rec.id_concept_parent;

            uri_value = opentheso_get_uri(theso_rec.original_uri_is_ark, concept_rec.id_ark, theso_rec.original_uri, theso_rec.original_uri_is_handle,
                                          concept_rec.id_handle, theso_rec.original_uri_is_doi, concept_rec.id_doi, facet_rec.id_concept_parent, id_theso, path);

            -- Notes
            note = '';
            example = '';
            changeNote = '';
            secopeNote = '';
            definition = '';
            historyNote = '';
            editorialNote = '';
            FOR note_concept_rec IN SELECT * FROM opentheso_get_notes(id_theso, facet_rec.id_facet)
                LOOP
                    IF (note_concept_rec.note_notetypecode = 'note') THEN
                        note = note || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'scopeNote') THEN
                        secopeNote = secopeNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'historyNote') THEN
                        historyNote = historyNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'definition') THEN
                        definition = definition || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'example') THEN
                        example = example || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'changeNote') THEN
                        changeNote = changeNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    ELSIF (note_concept_rec.note_notetypecode = 'editorialNote') THEN
                        editorialNote = editorialNote || note_concept_rec.note_lexicalvalue || sous_seperateur || note_concept_rec.note_lang || seperateur;
                    END IF;
                END LOOP;

            SELECT facet_rec.id_facet, facet_rec.lexical_value, facet_rec.created, facet_rec.modified, facet_rec.lang,
                   facet_rec.id_concept_parent, uri_value, definition, example, editorialNote, changeNote, secopeNote, note, historyNote INTO rec;
            RETURN NEXT rec;
        END LOOP;
END;
$$;


--
-- TOC entry 357 (class 1255 OID 192878)
-- Name: opentheso_get_gps(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_gps(id_thesorus character varying, id_con character varying) RETURNS TABLE(gps_latitude double precision, gps_longitude double precision, pos integer)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT latitude, longitude, gps.position
        FROM gps
        WHERE id_theso = id_thesorus
          AND id_concept = id_con;

end;
$$;


--
-- TOC entry 387 (class 1255 OID 192879)
-- Name: opentheso_get_grouplabel(character varying, character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_grouplabel(id_theso character varying, id_group character varying, id_lang character varying) RETURNS TABLE(libelle text)
    LANGUAGE plpgsql
AS $$
begin
    return query
        select lexicalvalue from concept_group_label where
            idthesaurus = id_theso
                                                       and LOWER(idgroup) = LOWER(id_group)
                                                       and lang = id_lang;
end;
$$;


--
-- TOC entry 400 (class 1255 OID 193654)
-- Name: opentheso_get_groups(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_groups(id_theso character varying, id_con character varying) RETURNS TABLE(group_id text, group_id_ark text, group_id_handle character varying, group_id_doi character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT concept_group.idgroup, concept_group.id_ark, concept_group.id_handle, concept_group.id_doi
        FROM concept_group_concept, concept_group
        WHERE
            concept_group.idgroup = concept_group_concept.idgroup
          AND concept_group.idthesaurus = concept_group_concept.idthesaurus
          AND concept_group_concept.idthesaurus = id_theso
          AND concept_group_concept.idconcept = id_con;

end;
$$;


--
-- TOC entry 390 (class 1255 OID 192881)
-- Name: opentheso_get_idconcept_from_idterm(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_idconcept_from_idterm(id_theso character varying, id_term1 character varying) RETURNS TABLE(id_concept1 character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT id_concept FROM preferred_term WHERE id_thesaurus = id_theso and id_term = id_term1;
end;
$$;


--
-- TOC entry 351 (class 1255 OID 192882)
-- Name: opentheso_get_images(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_images(id_theso character varying, id_con character varying) RETURNS TABLE(name character varying, copyright character varying, url character varying, creator character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT image_name, image_copyright, external_uri, image_creator
        FROM external_images
        WHERE id_thesaurus = id_theso
          AND id_concept = id_con;
end;
$$;


--
-- TOC entry 361 (class 1255 OID 192883)
-- Name: opentheso_get_labelfacet(character varying, character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_labelfacet(id_theso character varying, idfacet character varying, id_lang character varying) RETURNS TABLE(libelle character varying)
    LANGUAGE plpgsql
AS $$

begin
    return query
        select lexical_value from node_label where
            id_facet = idfacet
                                               and id_thesaurus = id_theso
                                               and lang = id_lang;

end;
$$;


--
-- TOC entry 405 (class 1255 OID 193664)
-- Name: opentheso_get_list_narrower_forgraph(character varying, character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_list_narrower_forgraph(idtheso character varying, idbt character varying, idlang character varying) RETURNS SETOF record
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    theso_rec record;
    rec record;
    con record;
    havechildren_rec record;
    preflab_rec record;
    altlab_rec record;
    definition_rec record;
    image_rec record;

    havechildren boolean;
    prefLab VARCHAR;
    altlabel VARCHAR;
    definition text;
    local_uri text;
    image text;

BEGIN
    SELECT * INTO theso_rec FROM preferences where id_thesaurus = idtheso;

    FOR con IN SELECT * FROM opentheso_get_narrowers_ignorefacet(idtheso, idbt)
        LOOP

            -- URI
            local_uri = opentheso_get_uri(theso_rec.original_uri_is_ark, con.idark, theso_rec.original_uri, theso_rec.original_uri_is_handle,
                                          con.idhandle, theso_rec.original_uri_is_doi, con.iddoi, con.idconcept2, idtheso, theso_rec.chemin_site);

-- prefLab
            preflab = '';
            SELECT * INTO preflab_rec FROM opentheso_get_conceptlabel(idtheso, con.idconcept2, idlang);
            preflab = preflab_rec.libelle;

            -- altLab
            altlabel = '';
            FOR altlab_rec IN SELECT * FROM opentheso_get_altlabel(idtheso, con.idconcept2, idlang, false)
                LOOP
                    altlabel = altlabel || altlab_rec.altlabel || seperateur;
                END LOOP;

            -- definition
            definition = '';
            FOR definition_rec IN SELECT * FROM opentheso_get_definitions(idtheso, con.idconcept2, idlang)
                LOOP
                    definition = definition || definition_rec.definition || seperateur;
                END LOOP;

            -- images
            image = '';
            FOR image_rec IN SELECT * FROM opentheso_get_images(idtheso, con.idconcept2)
                LOOP
                    image = image || image_rec.url || seperateur;
                END LOOP;

            -- childrens
            havechildren = false;
            SELECT opentheso_ishave_children(idtheso, con.idconcept2) INTO havechildren;

-- return
            SELECT con.idconcept2, local_uri, con.status, prefLab, altlabel, definition, havechildren, image INTO rec;

            RETURN NEXT rec;
        END LOOP;
END;
$$;


--
-- TOC entry 430 (class 1255 OID 193676)
-- Name: opentheso_get_list_narrower_fortree(character varying, character varying, character varying, boolean); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_list_narrower_fortree(idtheso character varying, idbt character varying, idlang character varying, private boolean) RETURNS SETOF record
    LANGUAGE plpgsql
AS $$
DECLARE
    rec record;
    con record;
    preflab_rec record;

    havechildren boolean;
    prefLab VARCHAR;

BEGIN

    FOR con IN SELECT * FROM opentheso_get_concept_son(idtheso, idbt, private)
        LOOP
            -- prefLab
            preflab = '';
            SELECT * INTO preflab_rec FROM opentheso_get_conceptlabel(idtheso, con.idconcept2, idlang);
            preflab = preflab_rec.libelle;


            -- altLab hiden
            havechildren = false;
            SELECT opentheso_ishave_children(idtheso, con.idconcept2) INTO havechildren;


            SELECT con.idconcept2, con.notation, con.status, prefLab, havechildren INTO rec;

            RETURN NEXT rec;
        END LOOP;
END;
$$;


--
-- TOC entry 380 (class 1255 OID 193665)
-- Name: opentheso_get_list_topterm_forgraph(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_list_topterm_forgraph(idtheso character varying, idlang character varying) RETURNS SETOF record
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';

    theso_rec record;
    rec record;
    con record;
    havechildren_rec record;
    preflab_rec record;
    altlab_rec record;
    definition_rec record;
    image_rec record;

    havechildren boolean;
    prefLab VARCHAR;
    altlabel VARCHAR;
    definition text;
    local_uri text;
    image text;

BEGIN
    SELECT * INTO theso_rec FROM preferences where id_thesaurus = idtheso;

    FOR con IN SELECT * FROM opentheso_get_topterms(idtheso)
        LOOP

        -- URI
        --	local_uri = theso_rec.chemin_site || '?idc=' || con.idconcept || '&idt=' || idtheso;

            local_uri = opentheso_get_uri(theso_rec.original_uri_is_ark, con.idark, theso_rec.original_uri, theso_rec.original_uri_is_handle,
                                          con.idhandle, theso_rec.original_uri_is_doi, con.iddoi, con.idconcept, idtheso, theso_rec.chemin_site);

-- prefLab
            preflab = '';
            SELECT * INTO preflab_rec FROM opentheso_get_conceptlabel(idtheso, con.idconcept, idlang);
            preflab = preflab_rec.libelle;

            -- altLab
            altlabel = '';
            FOR altlab_rec IN SELECT * FROM opentheso_get_altlabel(idtheso, con.idconcept, idlang, false)
                LOOP
                    altlabel = altlabel || altlab_rec.altlabel || seperateur;
                END LOOP;

            -- definition
            definition = '';
            FOR definition_rec IN SELECT * FROM opentheso_get_definitions(idtheso, con.idconcept, idlang)
                LOOP
                    definition = definition || definition_rec.definition || seperateur;
                END LOOP;

            -- images
            image = '';
            FOR image_rec IN SELECT * FROM opentheso_get_images(idtheso, con.idconcept)
                LOOP
                    image = image || image_rec.url || seperateur;
                END LOOP;

            -- childrens
            havechildren = false;
            SELECT opentheso_ishave_children(idtheso, con.idconcept) INTO havechildren;

-- return
            SELECT con.idconcept, local_uri, con.status, prefLab, altlabel, definition, havechildren, image INTO rec;

            RETURN NEXT rec;
        END LOOP;
END;
$$;


--
-- TOC entry 423 (class 1255 OID 192887)
-- Name: opentheso_get_narrowers(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_narrowers(id_theso character varying, id_bt character varying) RETURNS TABLE(notation character varying, status character varying, idconcept2 character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        select concept.notation, concept.status, hierarchical_relationship.id_concept2
        from hierarchical_relationship, concept
        where concept.id_thesaurus = hierarchical_relationship.id_thesaurus
          and concept.id_concept = hierarchical_relationship.id_concept2
          and hierarchical_relationship.id_thesaurus = id_theso
          and id_concept1 = id_bt
          and role LIKE 'NT%'
          and concept.status != 'CA'
          and id_concept2
            not in (
                  select id_concept from concept_facet, thesaurus_array
                  where concept_facet.id_facet = thesaurus_array.id_facet
                    and concept_facet.id_thesaurus = thesaurus_array.id_thesaurus
                    and thesaurus_array.id_concept_parent = id_bt
                    and thesaurus_array.id_thesaurus = id_theso)
        ORDER BY concept.notation ASC;
end;
$$;


--
-- TOC entry 424 (class 1255 OID 193663)
-- Name: opentheso_get_narrowers_ignorefacet(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_narrowers_ignorefacet(id_theso character varying, id_bt character varying) RETURNS TABLE(notation character varying, status character varying, idconcept2 character varying, idark character varying, idhandle character varying, iddoi character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        select concept.notation, concept.status, hierarchical_relationship.id_concept2,
               concept.id_ark, concept.id_handle, concept.id_doi
        from hierarchical_relationship, concept
        where concept.id_thesaurus = hierarchical_relationship.id_thesaurus
          and concept.id_concept = hierarchical_relationship.id_concept2
          and hierarchical_relationship.id_thesaurus = id_theso
          and id_concept1 = id_bt
          and role LIKE 'NT%'
          and concept.status != 'CA'
        ORDER BY concept.notation ASC;
end;
$$;


--
-- TOC entry 435 (class 1255 OID 193708)
-- Name: opentheso_get_next_nt(character varying, character varying, character varying, integer, integer, boolean); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_next_nt(idtheso character varying, idconcept character varying, idlang character varying, offset_ integer, step integer, ispublic boolean) RETURNS TABLE(narrower text)
    LANGUAGE plpgsql
AS $$
DECLARE
    seperateur constant varchar := '##';
    sous_seperateur constant varchar := '@@';
    theso_rec record;
    relation_rec record;
    narrower_text text := '';
    tmpLabel text;
    tmp text;

BEGIN
    SELECT * INTO theso_rec FROM preferences where id_thesaurus = idtheso;

-- Relations
    narrower_text = '';
    FOR relation_rec IN SELECT * FROM opentheso_get_nt(idtheso, idconcept, offset_, step, isPublic, idlang)
        LOOP
            tmpLabel := '';
            SELECT libelle INTO tmpLabel
            FROM opentheso_get_conceptlabel(idtheso, relation_rec.relationship_id_concept, idlang);

            tmp := opentheso_get_uri(theso_rec.original_uri_is_ark, relation_rec.relationship_id_ark, theso_rec.original_uri,
                                     theso_rec.original_uri_is_handle, relation_rec.relationship_id_handle, theso_rec.original_uri_is_doi,
                                     relation_rec.relationship_id_doi, relation_rec.relationship_id_concept, idtheso, theso_rec.chemin_site)
                       || sous_seperateur
                       || relation_rec.relationship_role
                       || sous_seperateur
                       || relation_rec.relationship_id_concept
                       || sous_seperateur
                || tmpLabel;

            narrower_text := narrower_text || tmp || seperateur;
        END LOOP;
    return query
        SELECT narrower_text;
END;
$$;


--
-- TOC entry 408 (class 1255 OID 192890)
-- Name: opentheso_get_note_concept(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_note_concept(id_theso character varying, id_con character varying) RETURNS TABLE(note_id integer, note_notetypecode text, note_lexicalvalue character varying, note_created timestamp without time zone, note_modified timestamp without time zone, note_lang character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT note.id, note.notetypecode, note.lexicalvalue, note.created, note.modified, note.lang
        FROM note, note_type
        WHERE note.notetypecode = note_type.code
          AND note_type.isconcept = true
          AND note.id_thesaurus = id_theso
          AND note.id_concept = id_con;

end;
$$;


--
-- TOC entry 412 (class 1255 OID 192891)
-- Name: opentheso_get_note_term(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_note_term(id_theso character varying, id_con character varying) RETURNS TABLE(note_id integer, note_notetypecode text, note_lexicalvalue character varying, note_created timestamp without time zone, note_modified timestamp without time zone, note_lang character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT note.id, note.notetypecode, note.lexicalvalue, note.created, note.modified, note.lang
        FROM note
        WHERE id_thesaurus = id_theso
          AND note.id_term IN (SELECT id_term
                               FROM preferred_term
                               WHERE id_thesaurus = id_theso
                                 AND id_concept = id_con);
end;
$$;


--
-- TOC entry 369 (class 1255 OID 193719)
-- Name: opentheso_get_notes(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_notes(id_theso character varying, id_con character varying) RETURNS TABLE(note_id integer, note_notetypecode text, note_lexicalvalue character varying, note_created timestamp without time zone, note_modified timestamp without time zone, note_lang character varying, note_source character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT note.id, note.notetypecode, note.lexicalvalue, note.created, note.modified, note.lang, note.notesource
        FROM note
        WHERE
            note.id_thesaurus = id_theso
          AND note.identifier = id_con
        ORDER BY
            note.notetypecode,
            note.lang;
end;
$$;


--
-- TOC entry 342 (class 1255 OID 193715)
-- Name: opentheso_get_nt(character varying, character varying, integer, integer, boolean, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_nt(id_theso character varying, id_con character varying, offset_ integer, step integer, isprivate boolean, idlang character varying) RETURNS TABLE(relationship_lexical_value character varying, relationship_id_concept character varying, relationship_role character varying, relationship_id_ark character varying, relationship_id_handle character varying, relationship_id_doi character varying, relationship_sort_key integer)
    LANGUAGE plpgsql
AS $_$
DECLARE
    sql_query text;
BEGIN

    IF isprivate THEN
        sql_query := '
            SELECT DISTINCT term.lexical_value, id_concept2, role, id_ark, id_handle, id_doi,
                CASE
                    WHEN term.lexical_value ~ ''^[0-9]+$'' THEN term.lexical_value::int
                    ELSE NULL
                END AS sort_key
            FROM hierarchical_relationship, concept con, preferred_term pt, term
            WHERE hierarchical_relationship.id_concept2 = con.id_concept
            AND hierarchical_relationship.id_thesaurus = con.id_thesaurus
            AND pt.id_concept = con.id_concept
            AND pt.id_thesaurus = con.id_thesaurus
            AND term.lang = $3
            AND pt.id_term = term.id_term
            AND hierarchical_relationship.id_thesaurus = $1
            AND hierarchical_relationship.id_concept1 = $2
            AND con.status != ''CA''
            AND role LIKE ''NT%''
            ORDER BY sort_key, term.lexical_value ASC';
    ELSE
        sql_query := '
            SELECT DISTINCT t.lexical_value, hr.id_concept2, hr.role, c.id_ark, c.id_handle, c.id_doi,
                CASE WHEN t.lexical_value ~ ''^[0-9]+$'' THEN t.lexical_value::int ELSE NULL END AS sort_key
            FROM hierarchical_relationship hr
            JOIN concept c ON hr.id_concept2 = c.id_concept AND hr.id_thesaurus = c.id_thesaurus
            JOIN preferred_term pt ON pt.id_concept = c.id_concept AND pt.id_thesaurus = c.id_thesaurus
            JOIN term t ON t.id_term = pt.id_term AND t.lang = $3
            LEFT JOIN concept_group_concept cgc ON cgc.idconcept = c.id_concept AND cgc.idthesaurus = c.id_thesaurus
            LEFT JOIN concept_group cg ON cg.idgroup = cgc.idgroup
            WHERE hr.id_thesaurus = $1
              AND hr.id_concept1 = $2
              AND c.status != ''CA''
              AND hr.role LIKE ''NT%''
              AND (cg.private IS NULL OR cg.private = false)
            ORDER BY sort_key, t.lexical_value ASC';
    END IF;

    -- Ajout pagination
    IF step > 0 THEN
        sql_query := sql_query || format(' OFFSET %s FETCH NEXT %s ROWS ONLY', offset_, step);
    END IF;

    -- Exécution
    RETURN QUERY EXECUTE sql_query USING id_theso, id_con, idlang;

END;
$_$;


--
-- TOC entry 385 (class 1255 OID 193717)
-- Name: opentheso_get_preflabel_traductions(character varying, character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_preflabel_traductions(id_theso character varying, id_con character varying, id_lang character varying) RETURNS TABLE(term_id character varying, term_lexical_value character varying, term_lang character varying, unique_id integer, flag_code character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        SELECT term.id_term, term.lexical_value, term.lang, term.id, languages_iso639.code_pays
        FROM term, preferred_term, languages_iso639
        WHERE term.id_term = preferred_term.id_term
          AND term.id_thesaurus = preferred_term.id_thesaurus
          AND term.lang = languages_iso639.iso639_1

          AND term.id_thesaurus = id_theso
          AND preferred_term.id_concept = id_con
          AND term.lang != id_lang
        ORDER BY term.lang;

end;
$$;


--
-- TOC entry 335 (class 1255 OID 192895)
-- Name: opentheso_get_relations(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_relations(id_theso character varying, id_con character varying) RETURNS TABLE(relationship_id_concept character varying, relationship_role character varying, relationship_id_ark character varying, relationship_id_handle character varying, relationship_id_doi character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        select id_concept2, role, id_ark, id_handle, id_doi
        from hierarchical_relationship, concept
        where  hierarchical_relationship.id_concept2 = concept.id_concept
          and hierarchical_relationship.id_thesaurus = concept.id_thesaurus
          and hierarchical_relationship.id_thesaurus = id_theso
          and hierarchical_relationship.id_concept1 = id_con
          and concept.status != 'CA';
end;
$$;


--
-- TOC entry 389 (class 1255 OID 193730)
-- Name: opentheso_get_rt(character varying, character varying, boolean); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_rt(id_theso character varying, id_con character varying, isprivate boolean) RETURNS TABLE(relationship_id_concept character varying, relationship_role character varying, relationship_id_ark character varying, relationship_id_handle character varying, relationship_id_doi character varying)
    LANGUAGE plpgsql
AS $_$

BEGIN
    RETURN QUERY
        SELECT id_concept2, role, id_ark, id_handle, id_doi
        FROM hierarchical_relationship, concept
        WHERE hierarchical_relationship.id_concept2 = concept.id_concept
          AND hierarchical_relationship.id_thesaurus = concept.id_thesaurus
          AND hierarchical_relationship.id_thesaurus = $1
          AND hierarchical_relationship.id_concept1 = $2
          AND concept.status != 'CA'
          AND role LIKE 'RT%';
END;
$_$;


--
-- TOC entry 346 (class 1255 OID 193661)
-- Name: opentheso_get_topterms(character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_topterms(id_theso character varying) RETURNS TABLE(notation character varying, status character varying, idconcept character varying, idark character varying, idhandle character varying, iddoi character varying)
    LANGUAGE plpgsql
AS $$
begin
    return query
        select concept.notation, concept.status, concept.id_concept, concept.id_ark, concept.id_handle, concept.id_doi
        from concept
        where
            concept.id_thesaurus = id_theso
          and concept.top_concept = true
          and concept.status != 'CA'
        ORDER BY concept.id_concept ASC;
end;
$$;


--
-- TOC entry 425 (class 1255 OID 193666)
-- Name: opentheso_get_uri(boolean, character varying, character varying, boolean, character varying, boolean, character varying, character varying, character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_get_uri(original_uri_is_ark boolean, id_ark character varying, original_uri character varying, original_uri_is_handle boolean, id_handle character varying, original_uri_is_doi boolean, id_doi character varying, id_concept character varying, id_theso character varying, path character varying) RETURNS character varying
    LANGUAGE plpgsql
AS $$
BEGIN

    path := (CASE
                 WHEN RIGHT(path, 1) = '/' THEN path  -- Si path se termine déjà par '/', on ne change rien
                 ELSE path || '/'  -- Sinon, on ajoute un '/'
        END);

    IF (original_uri_is_ark = true AND id_ark IS NOT NULL AND id_ark != '') THEN
        return original_uri || '/' || id_ark;
    ELSIF (original_uri_is_ark = true AND (id_ark IS NULL or id_ark = '')) THEN
        return path || '?idc=' || id_concept || '&idt=' || id_theso;

    ELSIF (original_uri_is_handle = true AND id_handle IS NOT NULL AND id_handle != '') THEN
        return 'https://hdl.handle.net/' || id_handle;
    ELSIF (original_uri_is_handle = true AND (id_handle IS NULL or id_handle = '')) THEN
        return path || '?idc=' || id_concept || '&idt=' || id_theso;

    ELSIF (original_uri_is_doi = true AND id_doi IS NOT NULL AND id_doi != '') THEN
        return 'https://doi.org/' || id_doi;
    ELSIF (original_uri IS NOT NULL AND original_uri != '') THEN
        return original_uri || '/?idc=' || id_concept || '&idt=' || id_theso;
    ELSE
        return path || '?idc=' || id_concept || '&idt=' || id_theso;
    end if;
end;
$$;


--
-- TOC entry 407 (class 1255 OID 192899)
-- Name: opentheso_isconcept_havefacet(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_isconcept_havefacet(id_theso character varying, id_co character varying) RETURNS boolean
    LANGUAGE plpgsql
AS $$
DECLARE
    rec record;
    havefacet boolean;
BEGIN
    select count(id_facet) INTO rec from thesaurus_array
    where
        id_thesaurus = id_theso
      and id_concept_parent = id_co;

    IF rec.count = 0 THEN
        havefacet := false;
    ELSE
        havefacet := true;
    END IF;
    RETURN havefacet;
END;
$$;


--
-- TOC entry 377 (class 1255 OID 192900)
-- Name: opentheso_isfacet_hasmembers(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_isfacet_hasmembers(idtheso character varying, idfacet character varying) RETURNS boolean
    LANGUAGE plpgsql
AS $$
DECLARE
    rec record;
    have_members boolean;
BEGIN
    -- Vérifier la première condition
    SELECT count(id_concept) INTO rec
    from concept_facet
    where concept_facet.id_thesaurus = idtheso
      and concept_facet.id_facet = idfacet;
    IF rec.count = 0 THEN
        have_members := false;
    ELSE
        have_members := true;
    END IF;
    RETURN have_members;
END;
$$;


--
-- TOC entry 348 (class 1255 OID 192901)
-- Name: opentheso_ishave_children(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.opentheso_ishave_children(id_theso character varying, id_co character varying) RETURNS boolean
    LANGUAGE plpgsql
AS $$
DECLARE
    rec1 record;
    rec2 record;
    havechildren boolean;
BEGIN
    -- Vérifier la première condition
    SELECT count(id_concept2) INTO rec1
    FROM hierarchical_relationship, concept
    WHERE
        hierarchical_relationship.id_concept2 = concept.id_concept
      AND hierarchical_relationship.id_thesaurus = concept.id_thesaurus
      AND hierarchical_relationship.id_thesaurus = id_theso
      AND id_concept1 = id_co
      AND role LIKE 'NT%'
      AND concept.status != 'CA';

    IF rec1.count = 0 THEN
        -- Vérifier la deuxième condition
        SELECT count(id_facet) INTO rec2
        FROM thesaurus_array
        WHERE
            id_concept_parent = id_co
          AND id_thesaurus = id_theso;

        IF rec2.count = 0 THEN
            havechildren := false;
        ELSE
            havechildren := true;
        END IF;
        RETURN havechildren;
    ELSE
        havechildren := true;
        RETURN havechildren;
    END IF;
END;
$$;


--
-- TOC entry 360 (class 1255 OID 192902)
-- Name: unaccent_string(text); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.unaccent_string(text) RETURNS text
    LANGUAGE plpgsql
AS $_$
DECLARE
    input_string text := $1;
BEGIN

    input_string := translate(input_string, 'âãäåāăąÁÂÃÄÅĀĂĄ', 'aaaaaaaaaaaaaaa');
    input_string := translate(input_string, 'èééêëēĕėęěĒĔĖĘĚÉ', 'eeeeeeeeeeeeeeee');
    input_string := translate(input_string, 'ìíîïìĩīĭÌÍÎÏÌĨĪĬ', 'iiiiiiiiiiiiiiii');
    input_string := translate(input_string, 'óôõöōŏőÒÓÔÕÖŌŎŐ', 'ooooooooooooooo');
    input_string := translate(input_string, 'ùúûüũūŭůÙÚÛÜŨŪŬŮ', 'uuuuuuuuuuuuuuuu');
    input_string := translate(input_string, '-_/()', '     ');

    return input_string;
END;
$_$;


--
-- TOC entry 426 (class 1255 OID 192903)
-- Name: update_table_preferences_displayusername(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.update_table_preferences_displayusername() RETURNS void
    LANGUAGE plpgsql
AS $$
begin
    IF NOT EXISTS(SELECT *  FROM information_schema.columns where table_name='preferences' AND column_name='display_user_name') THEN
        execute 'ALTER TABLE preferences ADD COLUMN display_user_name boolean DEFAULT false;';
    END IF;
end
$$;


--
-- TOC entry 416 (class 1255 OID 192904)
-- Name: update_table_preferences_useconcepttree(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.update_table_preferences_useconcepttree() RETURNS void
    LANGUAGE plpgsql
AS $$
begin
    IF NOT EXISTS(SELECT *  FROM information_schema.columns where table_name='preferences' AND column_name='useconcepttree') THEN
        execute 'ALTER TABLE preferences ADD COLUMN useconcepttree boolean DEFAULT false;';
    END IF;
end
$$;


--
-- TOC entry 219 (class 1259 OID 192905)
-- Name: alignement_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.alignement_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- TOC entry 220 (class 1259 OID 192906)
-- Name: alignement; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.alignement (
                                   id integer DEFAULT nextval('public.alignement_id_seq'::regclass) NOT NULL,
                                   created timestamp without time zone DEFAULT now() NOT NULL,
                                   modified timestamp without time zone DEFAULT now() NOT NULL,
                                   author integer,
                                   concept_target character varying,
                                   thesaurus_target character varying,
                                   uri_target character varying,
                                   alignement_id_type integer NOT NULL,
                                   internal_id_thesaurus character varying NOT NULL,
                                   internal_id_concept character varying,
                                   id_alignement_source integer,
                                   url_available boolean DEFAULT true NOT NULL
);


--
-- TOC entry 221 (class 1259 OID 192915)
-- Name: alignement_preferences_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.alignement_preferences_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 222 (class 1259 OID 192916)
-- Name: alignement_preferences; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.alignement_preferences (
                                               id integer DEFAULT nextval('public.alignement_preferences_id_seq'::regclass) NOT NULL,
                                               id_thesaurus character varying NOT NULL,
                                               id_user integer NOT NULL,
                                               id_concept_depart character varying NOT NULL,
                                               id_concept_tratees character varying,
                                               id_alignement_source integer NOT NULL
);


--
-- TOC entry 223 (class 1259 OID 192922)
-- Name: alignement_source__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.alignement_source__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 224 (class 1259 OID 192923)
-- Name: alignement_source; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.alignement_source (
                                          source character varying,
                                          requete character varying,
                                          type_rqt character varying NOT NULL,
                                          alignement_format character varying NOT NULL,
                                          id integer DEFAULT nextval('public.alignement_source__id_seq'::regclass) NOT NULL,
                                          id_user integer,
                                          description character varying,
                                          gps boolean DEFAULT false,
                                          source_filter character varying DEFAULT 'Opentheso'::character varying NOT NULL
);


--
-- TOC entry 225 (class 1259 OID 192931)
-- Name: alignement_type; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.alignement_type (
                                        id integer NOT NULL,
                                        label text NOT NULL,
                                        isocode text NOT NULL,
                                        label_skos character varying
);


--
-- TOC entry 226 (class 1259 OID 192936)
-- Name: bt_type; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.bt_type (
                                id integer NOT NULL,
                                relation character varying,
                                description_fr character varying,
                                description_en character varying
);


--
-- TOC entry 227 (class 1259 OID 192941)
-- Name: candidat_messages_id_message_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.candidat_messages_id_message_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 228 (class 1259 OID 192942)
-- Name: candidat_messages; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.candidat_messages (
                                          id_message integer DEFAULT nextval('public.candidat_messages_id_message_seq'::regclass) NOT NULL,
                                          value text NOT NULL,
                                          id_user integer,
                                          id_concept character varying,
                                          id_thesaurus character varying,
                                          date text
);


--
-- TOC entry 229 (class 1259 OID 192948)
-- Name: candidat_status; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.candidat_status (
                                        id_concept character varying NOT NULL,
                                        id_status integer,
                                        date date DEFAULT now() NOT NULL,
                                        id_user integer,
                                        id_thesaurus character varying,
                                        message text,
                                        id_user_admin integer
);


--
-- TOC entry 230 (class 1259 OID 192954)
-- Name: candidat_vote; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.candidat_vote (
                                      id_vote integer NOT NULL,
                                      id_user integer,
                                      id_concept character varying,
                                      id_thesaurus character varying,
                                      type_vote character varying(30),
                                      id_note character varying(30)
);


--
-- TOC entry 231 (class 1259 OID 192959)
-- Name: candidat_vote_id_vote_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.candidat_vote_id_vote_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 4531 (class 0 OID 0)
-- Dependencies: 231
-- Name: candidat_vote_id_vote_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.candidat_vote_id_vote_seq OWNED BY public.candidat_vote.id_vote;


--
-- TOC entry 232 (class 1259 OID 192960)
-- Name: compound_equivalence; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.compound_equivalence (
                                             id_split_nonpreferredterm text NOT NULL,
                                             id_preferredterm text NOT NULL
);


--
-- TOC entry 234 (class 1259 OID 192966)
-- Name: concept; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept (
                                id_concept character varying NOT NULL,
                                id_thesaurus character varying NOT NULL,
                                id_ark character varying DEFAULT ''::character varying,
                                created timestamp with time zone,
                                modified timestamp with time zone,
                                status character varying,
                                notation character varying DEFAULT ''::character varying,
                                top_concept boolean,
                                id integer NOT NULL,
                                gps boolean DEFAULT false,
                                id_handle character varying DEFAULT ''::character varying,
                                id_doi character varying DEFAULT ''::character varying,
                                creator integer DEFAULT '-1'::integer,
                                contributor integer DEFAULT '-1'::integer,
                                concept_type text DEFAULT 'concept'::text
);


--
-- TOC entry 233 (class 1259 OID 192965)
-- Name: concept__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.concept__id_seq
    START WITH 43
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 235 (class 1259 OID 192980)
-- Name: concept_candidat__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.concept_candidat__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 236 (class 1259 OID 192981)
-- Name: concept_candidat; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_candidat (
                                         id_concept character varying NOT NULL,
                                         id_thesaurus character varying NOT NULL,
                                         created timestamp with time zone DEFAULT now() NOT NULL,
                                         modified timestamp with time zone DEFAULT now() NOT NULL,
                                         status character varying DEFAULT 'a'::character varying,
                                         id integer DEFAULT nextval('public.concept_candidat__id_seq'::regclass),
                                         admin_message character varying,
                                         admin_id integer
);


--
-- TOC entry 237 (class 1259 OID 192990)
-- Name: concept_dcterms; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_dcterms (
                                        id_concept character varying NOT NULL,
                                        id_thesaurus character varying NOT NULL,
                                        name character varying NOT NULL,
                                        value character varying NOT NULL,
                                        language character varying,
                                        data_type character varying
);


--
-- TOC entry 238 (class 1259 OID 192995)
-- Name: concept_facet; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_facet (
                                      id_facet character varying NOT NULL,
                                      id_thesaurus text NOT NULL,
                                      id_concept text NOT NULL
);


--
-- TOC entry 239 (class 1259 OID 193000)
-- Name: concept_group__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.concept_group__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 240 (class 1259 OID 193001)
-- Name: concept_group; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_group (
                                      idgroup text NOT NULL,
                                      id_ark text NOT NULL,
                                      idthesaurus text NOT NULL,
                                      idtypecode text DEFAULT 'MT'::text NOT NULL,
                                      notation text,
                                      id integer DEFAULT nextval('public.concept_group__id_seq'::regclass) NOT NULL,
                                      numerotation integer,
                                      id_handle character varying DEFAULT ''::character varying,
                                      id_doi character varying DEFAULT ''::character varying,
                                      created timestamp without time zone,
                                      modified timestamp without time zone,
                                      private boolean DEFAULT false
);


--
-- TOC entry 241 (class 1259 OID 193010)
-- Name: concept_group_concept; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_group_concept (
                                              idgroup text NOT NULL,
                                              idthesaurus text NOT NULL,
                                              idconcept text NOT NULL
);


--
-- TOC entry 242 (class 1259 OID 193015)
-- Name: concept_group_historique__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.concept_group_historique__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 243 (class 1259 OID 193016)
-- Name: concept_group_historique; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_group_historique (
                                                 idgroup text NOT NULL,
                                                 id_ark text NOT NULL,
                                                 idthesaurus text NOT NULL,
                                                 idtypecode text NOT NULL,
                                                 idparentgroup text,
                                                 notation text,
                                                 idconcept text,
                                                 id integer DEFAULT nextval('public.concept_group_historique__id_seq'::regclass) NOT NULL,
                                                 modified timestamp(6) with time zone DEFAULT now() NOT NULL,
                                                 id_user integer NOT NULL
);


--
-- TOC entry 244 (class 1259 OID 193023)
-- Name: concept_group_label_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.concept_group_label_id_seq
    START WITH 60
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 245 (class 1259 OID 193024)
-- Name: concept_group_label; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_group_label (
                                            id integer DEFAULT nextval('public.concept_group_label_id_seq'::regclass) NOT NULL,
                                            lexicalvalue text NOT NULL,
                                            created timestamp without time zone DEFAULT now() NOT NULL,
                                            modified timestamp without time zone DEFAULT now() NOT NULL,
                                            lang character varying NOT NULL,
                                            idthesaurus text NOT NULL,
                                            idgroup text NOT NULL
);


--
-- TOC entry 246 (class 1259 OID 193032)
-- Name: concept_group_label_historique__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.concept_group_label_historique__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 247 (class 1259 OID 193033)
-- Name: concept_group_label_historique; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_group_label_historique (
                                                       id integer DEFAULT nextval('public.concept_group_label_historique__id_seq'::regclass) NOT NULL,
                                                       lexicalvalue text NOT NULL,
                                                       modified timestamp(6) without time zone DEFAULT now() NOT NULL,
                                                       lang character varying(5) NOT NULL,
                                                       idthesaurus text NOT NULL,
                                                       idgroup text NOT NULL,
                                                       id_user integer NOT NULL
);


--
-- TOC entry 248 (class 1259 OID 193040)
-- Name: concept_group_type; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_group_type (
                                           code text NOT NULL,
                                           label text NOT NULL,
                                           skoslabel text
);


--
-- TOC entry 249 (class 1259 OID 193045)
-- Name: concept_historique__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.concept_historique__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 250 (class 1259 OID 193046)
-- Name: concept_historique; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_historique (
                                           id_concept character varying NOT NULL,
                                           id_thesaurus character varying NOT NULL,
                                           id_ark character varying,
                                           modified timestamp(6) with time zone DEFAULT now() NOT NULL,
                                           status character varying,
                                           notation character varying DEFAULT ''::character varying,
                                           top_concept boolean,
                                           id_group character varying NOT NULL,
                                           id integer DEFAULT nextval('public.concept_historique__id_seq'::regclass),
                                           id_user integer NOT NULL
);


--
-- TOC entry 331 (class 1259 OID 193728)
-- Name: concept_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.concept ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.concept_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
    );


--
-- TOC entry 251 (class 1259 OID 193054)
-- Name: concept_replacedby; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_replacedby (
                                           id_concept1 character varying NOT NULL,
                                           id_concept2 character varying NOT NULL,
                                           id_thesaurus character varying NOT NULL,
                                           modified timestamp with time zone DEFAULT now() NOT NULL,
                                           id_user integer NOT NULL
);


--
-- TOC entry 252 (class 1259 OID 193060)
-- Name: concept_term_candidat; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_term_candidat (
                                              id_concept character varying NOT NULL,
                                              id_term character varying NOT NULL,
                                              id_thesaurus character varying NOT NULL
);


--
-- TOC entry 253 (class 1259 OID 193065)
-- Name: concept_type; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concept_type (
                                     code text NOT NULL,
                                     label_fr text NOT NULL,
                                     label_en text,
                                     reciprocal boolean DEFAULT false,
                                     id_theso character varying DEFAULT 'all'::character varying NOT NULL
);


--
-- TOC entry 254 (class 1259 OID 193072)
-- Name: copyright; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.copyright (
                                  id_thesaurus character varying NOT NULL,
                                  copyright character varying
);


--
-- TOC entry 255 (class 1259 OID 193077)
-- Name: corpus_link; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.corpus_link (
                                    id_theso character varying NOT NULL,
                                    corpus_name character varying NOT NULL,
                                    uri_count character varying,
                                    uri_link character varying NOT NULL,
                                    active boolean DEFAULT false,
                                    only_uri_link boolean DEFAULT false,
                                    sort integer,
                                    omeka_s boolean DEFAULT false
);


--
-- TOC entry 256 (class 1259 OID 193084)
-- Name: custom_concept_attribute; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.custom_concept_attribute (
                                                 "idConcept" character varying NOT NULL,
                                                 "lexicalValue" character varying,
                                                 "customAttributeType" character varying,
                                                 lang character varying
);


--
-- TOC entry 257 (class 1259 OID 193089)
-- Name: custom_term_attribute; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.custom_term_attribute (
                                              identifier character varying NOT NULL,
                                              "lexicalValue" character varying,
                                              "customAttributeType" character varying,
                                              lang character varying
);




--
-- TOC entry 258 (class 1259 OID 193094)
-- Name: external_images; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.external_images (
                                        id_concept character varying NOT NULL,
                                        id_thesaurus character varying NOT NULL,
                                        image_name character varying NOT NULL,
                                        image_copyright character varying NOT NULL,
                                        id_user integer,
                                        external_uri character varying DEFAULT ''::character varying NOT NULL,
                                        id integer NOT NULL,
                                        image_creator character varying
);


--
-- TOC entry 259 (class 1259 OID 193100)
-- Name: external_images_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.external_images ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.external_images_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
    );


--
-- TOC entry 260 (class 1259 OID 193101)
-- Name: external_resources; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.external_resources (
                                           id_concept character varying NOT NULL,
                                           id_thesaurus character varying NOT NULL,
                                           description character varying,
                                           id_user integer,
                                           external_uri character varying DEFAULT ''::character varying NOT NULL
);


--
-- TOC entry 261 (class 1259 OID 193107)
-- Name: facet_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.facet_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 262 (class 1259 OID 193108)
-- Name: gps; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.gps (
                            id_concept character varying NOT NULL,
                            id_theso character varying NOT NULL,
                            latitude double precision NOT NULL,
                            longitude double precision NOT NULL,
                            id integer NOT NULL,
                            "position" integer
);


--
-- TOC entry 263 (class 1259 OID 193113)
-- Name: gps_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.gps ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.gps_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
    );


--
-- TOC entry 264 (class 1259 OID 193114)
-- Name: gps_preferences_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.gps_preferences_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 265 (class 1259 OID 193115)
-- Name: graph_view; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.graph_view (
                                   id integer NOT NULL,
                                   name character varying,
                                   description character varying,
                                   id_user integer DEFAULT 1 NOT NULL
);


--
-- TOC entry 266 (class 1259 OID 193121)
-- Name: graph_view_exported_concept_branch; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.graph_view_exported_concept_branch (
                                                           id integer NOT NULL,
                                                           graph_view_id integer,
                                                           top_concept_id character varying,
                                                           top_concept_thesaurus_id character varying
);


--
-- TOC entry 267 (class 1259 OID 193126)
-- Name: graph_view_exported_concept_branch_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.graph_view_exported_concept_branch ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.graph_view_exported_concept_branch_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
    );


--
-- TOC entry 268 (class 1259 OID 193127)
-- Name: graph_view_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.graph_view ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.graph_view_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
    );


--
-- TOC entry 269 (class 1259 OID 193128)
-- Name: hierarchical_relationship; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.hierarchical_relationship (
                                                  id_concept1 character varying NOT NULL,
                                                  id_thesaurus character varying NOT NULL,
                                                  role character varying NOT NULL,
                                                  id_concept2 character varying NOT NULL
);


--
-- TOC entry 270 (class 1259 OID 193133)
-- Name: hierarchical_relationship_historique; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.hierarchical_relationship_historique (
                                                             id_concept1 character varying NOT NULL,
                                                             id_thesaurus character varying NOT NULL,
                                                             role character varying NOT NULL,
                                                             id_concept2 character varying NOT NULL,
                                                             modified timestamp(6) with time zone DEFAULT now() NOT NULL,
                                                             id_user integer NOT NULL,
                                                             action character varying NOT NULL
);


--
-- TOC entry 271 (class 1259 OID 193139)
-- Name: homepage; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.homepage (
                                 htmlcode character varying,
                                 lang character varying
);


--
-- TOC entry 272 (class 1259 OID 193144)
-- Name: info; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.info (
                             version_opentheso character varying NOT NULL,
                             version_bdd character varying NOT NULL,
                             googleanalytics character varying
);


--
-- TOC entry 273 (class 1259 OID 193149)
-- Name: languages_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.languages_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 274 (class 1259 OID 193150)
-- Name: languages_iso639; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.languages_iso639 (
                                         iso639_1 character varying,
                                         iso639_2 character varying,
                                         english_name character varying,
                                         french_name character varying,
                                         id integer DEFAULT nextval('public.languages_id_seq'::regclass) NOT NULL,
                                         code_pays character varying
);


--
-- TOC entry 275 (class 1259 OID 193156)
-- Name: thesaurus_array_facet_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.thesaurus_array_facet_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 276 (class 1259 OID 193157)
-- Name: node_label; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.node_label (
                                   id_thesaurus character varying NOT NULL,
                                   lexical_value character varying,
                                   created timestamp with time zone DEFAULT now() NOT NULL,
                                   modified timestamp with time zone DEFAULT now() NOT NULL,
                                   lang character varying NOT NULL,
                                   id integer DEFAULT nextval('public.thesaurus_array_facet_id_seq'::regclass) NOT NULL,
                                   id_facet character varying NOT NULL
);


--
-- TOC entry 277 (class 1259 OID 193165)
-- Name: non_preferred_term; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.non_preferred_term (
                                           id_term character varying NOT NULL,
                                           lexical_value character varying NOT NULL,
                                           lang character varying NOT NULL,
                                           id_thesaurus text NOT NULL,
                                           created timestamp with time zone DEFAULT now() NOT NULL,
                                           modified timestamp with time zone DEFAULT now() NOT NULL,
                                           source character varying,
                                           status character varying,
                                           hiden boolean DEFAULT false NOT NULL,
                                           id integer NOT NULL,
                                           lexical_value_norm text GENERATED ALWAYS AS (public.f_unaccent(lower((lexical_value)::text))) STORED
);


--
-- TOC entry 278 (class 1259 OID 193173)
-- Name: non_preferred_term_historique; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.non_preferred_term_historique (
                                                      id_term character varying NOT NULL,
                                                      lexical_value character varying NOT NULL,
                                                      lang character varying NOT NULL,
                                                      id_thesaurus text NOT NULL,
                                                      modified timestamp(6) with time zone DEFAULT now() NOT NULL,
                                                      source character varying,
                                                      status character varying,
                                                      hiden boolean DEFAULT false NOT NULL,
                                                      id_user integer NOT NULL,
                                                      action character varying NOT NULL
);


--
-- TOC entry 279 (class 1259 OID 193180)
-- Name: non_preferred_term_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.non_preferred_term ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.non_preferred_term_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
    );


--
-- TOC entry 280 (class 1259 OID 193181)
-- Name: note__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.note__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 281 (class 1259 OID 193182)
-- Name: note; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.note (
                             id integer DEFAULT nextval('public.note__id_seq'::regclass) NOT NULL,
                             notetypecode text NOT NULL,
                             id_thesaurus character varying NOT NULL,
                             id_term character varying,
                             id_concept character varying,
                             lang character varying NOT NULL,
                             lexicalvalue character varying NOT NULL,
                             created timestamp without time zone DEFAULT now() NOT NULL,
                             modified timestamp without time zone DEFAULT now() NOT NULL,
                             id_user integer,
                             notesource character varying,
                             identifier character varying
);


--
-- TOC entry 282 (class 1259 OID 193190)
-- Name: note_historique__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.note_historique__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 283 (class 1259 OID 193191)
-- Name: note_historique; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.note_historique (
                                        id integer DEFAULT nextval('public.note_historique__id_seq'::regclass) NOT NULL,
                                        notetypecode text NOT NULL,
                                        id_thesaurus character varying NOT NULL,
                                        id_term character varying,
                                        id_concept character varying,
                                        lang character varying NOT NULL,
                                        lexicalvalue character varying NOT NULL,
                                        modified timestamp(6) without time zone DEFAULT now() NOT NULL,
                                        id_user integer NOT NULL,
                                        action_performed character varying
);


--
-- TOC entry 284 (class 1259 OID 193198)
-- Name: note_type; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.note_type (
                                  code text NOT NULL,
                                  isterm boolean NOT NULL,
                                  isconcept boolean NOT NULL,
                                  label_fr character varying,
                                  label_en character varying,
                                  CONSTRAINT chk_not_false_values CHECK ((NOT ((isterm = false) AND (isconcept = false))))
);


--
-- TOC entry 285 (class 1259 OID 193204)
-- Name: nt_type; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.nt_type (
                                id integer NOT NULL,
                                relation character varying,
                                description_fr character varying,
                                description_en character varying
);


--
-- TOC entry 333 (class 1259 OID 193763)
-- Name: password_reset_token; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.password_reset_token (
                                             id bigint NOT NULL,
                                             token character varying(64) NOT NULL,
                                             id_user integer NOT NULL,
                                             expires_at timestamp without time zone NOT NULL,
                                             used boolean DEFAULT false NOT NULL
);


--
-- TOC entry 332 (class 1259 OID 193762)
-- Name: password_reset_token_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.password_reset_token_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 4532 (class 0 OID 0)
-- Dependencies: 332
-- Name: password_reset_token_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.password_reset_token_id_seq OWNED BY public.password_reset_token.id;


--
-- TOC entry 286 (class 1259 OID 193209)
-- Name: permuted; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.permuted (
                                 ord integer NOT NULL,
                                 id_concept character varying NOT NULL,
                                 id_group character varying NOT NULL,
                                 id_thesaurus character varying NOT NULL,
                                 id_lang character varying NOT NULL,
                                 lexical_value character varying NOT NULL,
                                 ispreferredterm boolean NOT NULL,
                                 original_value character varying
);


--
-- TOC entry 287 (class 1259 OID 193214)
-- Name: pref__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.pref__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 288 (class 1259 OID 193215)
-- Name: preferences; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.preferences (
                                    id_pref integer DEFAULT nextval('public.pref__id_seq'::regclass) NOT NULL,
                                    id_thesaurus character varying NOT NULL,
                                    source_lang character varying DEFAULT 'fr'::character varying,
                                    identifier_type integer DEFAULT 2,
                                    chemin_site character varying DEFAULT 'http://mondomaine.fr/'::character varying,
                                    webservices boolean DEFAULT true,
                                    use_ark boolean DEFAULT false,
                                    server_ark character varying DEFAULT 'http://ark.mondomaine.fr/ark:/'::character varying,
                                    id_naan character varying DEFAULT '66666'::character varying NOT NULL,
                                    prefix_ark character varying DEFAULT 'crt'::character varying NOT NULL,
                                    user_ark character varying,
                                    pass_ark character varying,
                                    use_handle boolean DEFAULT false,
                                    user_handle character varying,
                                    pass_handle character varying,
                                    path_key_handle character varying DEFAULT '/certificat/key.p12'::character varying,
                                    path_cert_handle character varying DEFAULT '/certificat/cacerts2'::character varying,
                                    url_api_handle character varying DEFAULT 'https://handle-server.mondomaine.fr:8001/api/handles/'::character varying NOT NULL,
                                    prefix_handle character varying DEFAULT '66.666.66666'::character varying NOT NULL,
                                    private_prefix_handle character varying DEFAULT 'crt'::character varying NOT NULL,
                                    preferredname character varying,
                                    original_uri character varying,
                                    original_uri_is_ark boolean DEFAULT false,
                                    original_uri_is_handle boolean DEFAULT false,
                                    uri_ark character varying DEFAULT 'https://ark.mom.fr/ark:/'::character varying,
                                    generate_handle boolean DEFAULT false,
                                    auto_expand_tree boolean DEFAULT true,
                                    sort_by_notation boolean DEFAULT false,
                                    tree_cache boolean DEFAULT false,
                                    original_uri_is_doi boolean DEFAULT false,
                                    use_ark_local boolean DEFAULT false,
                                    naan_ark_local character varying DEFAULT ''::character varying,
                                    prefix_ark_local character varying DEFAULT ''::character varying,
                                    sizeid_ark_local integer DEFAULT 10,
                                    breadcrumb boolean DEFAULT true,
                                    useconcepttree boolean DEFAULT false,
                                    display_user_name boolean DEFAULT false,
                                    suggestion boolean DEFAULT false,
                                    use_custom_relation boolean DEFAULT false,
                                    uppercase_for_ark boolean DEFAULT false,
                                    show_historynote boolean DEFAULT false,
                                    show_editorialnote boolean DEFAULT false,
                                    use_handle_with_certificat boolean DEFAULT true,
                                    admin_handle character varying,
                                    index_handle integer,
                                    use_deepl_translation boolean DEFAULT false,
                                    deepl_api_key character varying,
                                    koha_link boolean DEFAULT false,
                                    use_openark boolean DEFAULT false,
                                    server_openark character varying(255) DEFAULT 'http://ark.mondomaine.fr/ark:/'::character varying,
                                    naan_openark character varying(20) DEFAULT '66666'::character varying,
                                    prefix_openark character varying(50) DEFAULT 'crt'::character varying,
                                    api_key_openark character varying(255)
);


--
-- TOC entry 289 (class 1259 OID 193257)
-- Name: preferences_sparql; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.preferences_sparql (
                                           adresse_serveur character varying,
                                           mot_de_passe character varying,
                                           nom_d_utilisateur character varying,
                                           graph character varying,
                                           synchronisation boolean DEFAULT false NOT NULL,
                                           thesaurus character varying NOT NULL,
                                           heure time without time zone
);


--
-- TOC entry 290 (class 1259 OID 193263)
-- Name: preferred_term; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.preferred_term (
                                       id_concept character varying NOT NULL,
                                       id_term character varying NOT NULL,
                                       id_thesaurus character varying NOT NULL
);


--
-- TOC entry 291 (class 1259 OID 193268)
-- Name: project_description; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.project_description (
                                            id integer NOT NULL,
                                            id_group character varying(256),
                                            lang character varying(256),
                                            description text
);


--
-- TOC entry 292 (class 1259 OID 193273)
-- Name: project_description_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.project_description ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.project_description_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
    );


--
-- TOC entry 293 (class 1259 OID 193274)
-- Name: proposition; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.proposition (
                                    id_concept character varying NOT NULL,
                                    id_user integer NOT NULL,
                                    id_thesaurus character varying NOT NULL,
                                    note text,
                                    created timestamp with time zone DEFAULT now() NOT NULL,
                                    modified timestamp with time zone DEFAULT now() NOT NULL,
                                    concept_parent character varying,
                                    id_group character varying
);


--
-- TOC entry 294 (class 1259 OID 193281)
-- Name: proposition_modification; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.proposition_modification (
                                                 id integer NOT NULL,
                                                 id_concept character varying NOT NULL,
                                                 id_theso character varying NOT NULL,
                                                 status character varying NOT NULL,
                                                 nom character varying NOT NULL,
                                                 email character varying NOT NULL,
                                                 commentaire character varying,
                                                 approuve_par character varying,
                                                 approuve_date timestamp with time zone,
                                                 lang character varying,
                                                 date character varying,
                                                 admin_comment character varying
);


--
-- TOC entry 295 (class 1259 OID 193286)
-- Name: proposition_modification_detail; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.proposition_modification_detail (
                                                        id integer NOT NULL,
                                                        id_proposition integer NOT NULL,
                                                        categorie character varying NOT NULL,
                                                        value character varying NOT NULL,
                                                        action character varying,
                                                        lang character varying,
                                                        old_value character varying,
                                                        hiden boolean,
                                                        status character varying,
                                                        id_term character varying
);


--
-- TOC entry 296 (class 1259 OID 193291)
-- Name: proposition_modification_detail_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.proposition_modification_detail ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.proposition_modification_detail_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
    );


--
-- TOC entry 297 (class 1259 OID 193292)
-- Name: proposition_modification_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.proposition_modification ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.proposition_modification_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
    );


--
-- TOC entry 298 (class 1259 OID 193293)
-- Name: relation_group; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.relation_group (
                                       id_group1 character varying NOT NULL,
                                       id_thesaurus character varying NOT NULL,
                                       relation character varying NOT NULL,
                                       id_group2 character varying NOT NULL
);


--
-- TOC entry 299 (class 1259 OID 193298)
-- Name: releases; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.releases (
                                 id integer NOT NULL,
                                 version character varying(256),
                                 url text,
                                 date date,
                                 description text
);


--
-- TOC entry 300 (class 1259 OID 193303)
-- Name: releases_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.releases ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.releases_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
    );


--
-- TOC entry 301 (class 1259 OID 193304)
-- Name: roles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.roles (
                              id integer NOT NULL,
                              name character varying,
                              description character varying
);


--
-- TOC entry 302 (class 1259 OID 193309)
-- Name: role_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.role_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 4533 (class 0 OID 0)
-- Dependencies: 302
-- Name: role_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.role_id_seq OWNED BY public.roles.id;


--
-- TOC entry 303 (class 1259 OID 193310)
-- Name: routine_mail; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.routine_mail (
                                     id_thesaurus character varying NOT NULL,
                                     alert_cdt boolean DEFAULT true,
                                     debut_env_cdt_propos date NOT NULL,
                                     debut_env_cdt_valid date NOT NULL,
                                     period_env_cdt_propos integer NOT NULL,
                                     period_env_cdt_valid integer NOT NULL
);


--
-- TOC entry 304 (class 1259 OID 193316)
-- Name: split_non_preferred_term; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.split_non_preferred_term (
);


--
-- TOC entry 305 (class 1259 OID 193319)
-- Name: status; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.status (
                               id_status integer NOT NULL,
                               value text
);


--
-- TOC entry 306 (class 1259 OID 193324)
-- Name: status_id_status_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.status_id_status_seq
    START WITH 1
    INCREMENT BY 1
    MINVALUE 0
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 307 (class 1259 OID 193325)
-- Name: status_id_status_seq1; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.status_id_status_seq1
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 4534 (class 0 OID 0)
-- Dependencies: 307
-- Name: status_id_status_seq1; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.status_id_status_seq1 OWNED BY public.status.id_status;


--
-- TOC entry 308 (class 1259 OID 193326)
-- Name: term__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.term__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 309 (class 1259 OID 193327)
-- Name: term; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.term (
                             id_term character varying NOT NULL,
                             lexical_value character varying NOT NULL,
                             lang character varying NOT NULL,
                             id_thesaurus text NOT NULL,
                             created timestamp with time zone DEFAULT now() NOT NULL,
                             modified timestamp with time zone DEFAULT now() NOT NULL,
                             source character varying,
                             status character varying DEFAULT 'D'::character varying,
                             id integer DEFAULT nextval('public.term__id_seq'::regclass) NOT NULL,
                             contributor integer,
                             creator integer,
                             lexical_value_norm text GENERATED ALWAYS AS (public.f_unaccent(lower((lexical_value)::text))) STORED
);


--
-- TOC entry 310 (class 1259 OID 193336)
-- Name: term_candidat__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.term_candidat__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 311 (class 1259 OID 193337)
-- Name: term_candidat; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.term_candidat (
                                      id_term character varying NOT NULL,
                                      lexical_value character varying NOT NULL,
                                      lang character varying NOT NULL,
                                      id_thesaurus text NOT NULL,
                                      created timestamp with time zone DEFAULT now() NOT NULL,
                                      modified timestamp with time zone DEFAULT now() NOT NULL,
                                      contributor integer NOT NULL,
                                      id integer DEFAULT nextval('public.term_candidat__id_seq'::regclass) NOT NULL
);


--
-- TOC entry 312 (class 1259 OID 193345)
-- Name: term_historique__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.term_historique__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 313 (class 1259 OID 193346)
-- Name: term_historique; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.term_historique (
                                        id_term character varying NOT NULL,
                                        lexical_value character varying NOT NULL,
                                        lang character varying NOT NULL,
                                        id_thesaurus text NOT NULL,
                                        modified timestamp(6) with time zone DEFAULT now() NOT NULL,
                                        source character varying,
                                        status character varying DEFAULT 'D'::character varying,
                                        id integer DEFAULT nextval('public.term_historique__id_seq'::regclass) NOT NULL,
                                        id_user integer NOT NULL,
                                        action character varying
);


--
-- TOC entry 314 (class 1259 OID 193354)
-- Name: thesaurus_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.thesaurus_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 315 (class 1259 OID 193355)
-- Name: thesaurus; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.thesaurus (
                                  id_thesaurus character varying NOT NULL,
                                  id_ark character varying NOT NULL,
                                  created timestamp without time zone DEFAULT now() NOT NULL,
                                  modified timestamp without time zone DEFAULT now() NOT NULL,
                                  id integer DEFAULT nextval('public.thesaurus_id_seq'::regclass) NOT NULL,
                                  private boolean DEFAULT false
);


--
-- TOC entry 316 (class 1259 OID 193364)
-- Name: thesaurus_alignement_source; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.thesaurus_alignement_source (
                                                    id_thesaurus character varying NOT NULL,
                                                    id_alignement_source integer NOT NULL
);


--
-- TOC entry 317 (class 1259 OID 193369)
-- Name: thesaurus_array; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.thesaurus_array (
                                        id_thesaurus character varying NOT NULL,
                                        id_concept_parent character varying NOT NULL,
                                        ordered boolean DEFAULT false NOT NULL,
                                        notation character varying,
                                        id_facet character varying NOT NULL,
                                        created timestamp with time zone,
                                        modified timestamp with time zone,
                                        contributor integer DEFAULT '-1'::integer
);


--
-- TOC entry 318 (class 1259 OID 193376)
-- Name: thesaurus_dcterms; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.thesaurus_dcterms (
                                          id_thesaurus character varying NOT NULL,
                                          name character varying NOT NULL,
                                          value character varying NOT NULL,
                                          language character varying,
                                          id bigint NOT NULL,
                                          data_type character varying
);


--
-- TOC entry 319 (class 1259 OID 193381)
-- Name: thesaurus_dcterms_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.thesaurus_dcterms ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.thesaurus_dcterms_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
    );


--
-- TOC entry 320 (class 1259 OID 193382)
-- Name: thesaurus_label; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.thesaurus_label (
                                        id_thesaurus character varying NOT NULL,
                                        contributor character varying,
                                        coverage character varying,
                                        creator character varying,
                                        created timestamp without time zone DEFAULT now() NOT NULL,
                                        modified timestamp without time zone DEFAULT now() NOT NULL,
                                        description character varying,
                                        format character varying,
                                        lang character varying NOT NULL,
                                        publisher character varying,
                                        relation character varying,
                                        rights character varying,
                                        source character varying,
                                        subject character varying,
                                        title character varying NOT NULL,
                                        type character varying
);


--
-- TOC entry 321 (class 1259 OID 193389)
-- Name: thesohomepage; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.thesohomepage (
                                      htmlcode character varying,
                                      lang character varying,
                                      idtheso character varying
);


--
-- TOC entry 322 (class 1259 OID 193394)
-- Name: user__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.user__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 323 (class 1259 OID 193395)
-- Name: user_group_label__id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.user_group_label__id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- TOC entry 324 (class 1259 OID 193396)
-- Name: user_group_label; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_group_label (
                                         id_group integer DEFAULT nextval('public.user_group_label__id_seq'::regclass) NOT NULL,
                                         label_group character varying
);


--
-- TOC entry 325 (class 1259 OID 193402)
-- Name: user_group_thesaurus; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_group_thesaurus (
                                             id_group integer NOT NULL,
                                             id_thesaurus character varying NOT NULL
);


--
-- TOC entry 326 (class 1259 OID 193407)
-- Name: user_role_group; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_role_group (
                                        id_user integer NOT NULL,
                                        id_role integer NOT NULL,
                                        id_group integer NOT NULL
);


--
-- TOC entry 327 (class 1259 OID 193410)
-- Name: user_role_only_on; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_role_only_on (
                                          id_user integer NOT NULL,
                                          id_role integer NOT NULL,
                                          id_theso character varying NOT NULL,
                                          id_group integer
);


--
-- TOC entry 328 (class 1259 OID 193415)
-- Name: users; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.users (
                              id_user integer DEFAULT nextval('public.user__id_seq'::regclass) NOT NULL,
                              username character varying NOT NULL,
                              password character varying NOT NULL,
                              active boolean DEFAULT true NOT NULL,
                              mail character varying NOT NULL,
                              passtomodify boolean DEFAULT false,
                              alertmail boolean DEFAULT false,
                              issuperadmin boolean DEFAULT false,
                              apikey character varying,
                              key_never_expire boolean DEFAULT false NOT NULL,
                              key_expires_at date,
                              isservice_account boolean DEFAULT false NOT NULL,
                              key_description character varying
);


--
-- TOC entry 329 (class 1259 OID 193427)
-- Name: users_historique; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.users_historique (
                                         id_user integer NOT NULL,
                                         username character varying,
                                         created timestamp(6) with time zone DEFAULT now() NOT NULL,
                                         modified timestamp(6) with time zone DEFAULT now() NOT NULL,
                                         delete timestamp(6) with time zone
);


--
-- TOC entry 330 (class 1259 OID 193434)
-- Name: version_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.version_history (
                                        "idVersionhistory" character varying NOT NULL,
                                        "idThesaurus" character varying NOT NULL,
                                        date date,
                                        "versionNote" character varying,
                                        "currentVersion" boolean,
                                        "thisVersion" boolean NOT NULL
);


--
-- TOC entry 3917 (class 2604 OID 193439)
-- Name: candidat_vote id_vote; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.candidat_vote ALTER COLUMN id_vote SET DEFAULT nextval('public.candidat_vote_id_vote_seq'::regclass);


--
-- TOC entry 4047 (class 2604 OID 193766)
-- Name: password_reset_token id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_token ALTER COLUMN id SET DEFAULT nextval('public.password_reset_token_id_seq'::regclass);


--
-- TOC entry 4015 (class 2604 OID 193440)
-- Name: roles id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles ALTER COLUMN id SET DEFAULT nextval('public.role_id_seq'::regclass);


--
-- TOC entry 4017 (class 2604 OID 193441)
-- Name: status id_status; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.status ALTER COLUMN id_status SET DEFAULT nextval('public.status_id_status_seq1'::regclass);


--
-- TOC entry 4410 (class 0 OID 192906)
-- Dependencies: 220
-- Data for Name: alignement; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4412 (class 0 OID 192916)
-- Dependencies: 222
-- Data for Name: alignement_preferences; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4414 (class 0 OID 192923)
-- Dependencies: 224
-- Data for Name: alignement_source; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.alignement_source VALUES ('IdRefSujets', 'https://www.idref.fr/Sru/Solr?wt=json&version=2.2&start=&rows=100&indent=on&fl=id,ppn_z,affcourt_z&q=subjectheading_t:(##value##)%20AND%20recordtype_z:r', 'REST', 'json', 184, 1, 'alignement avec les Sujets de IdRef ABES Rameaux', false, 'IdRefSujets');
INSERT INTO public.alignement_source VALUES ('IdRefAuteurs', 'https://www.idref.fr/Sru/Solr?wt=json&q=nom_t:(##nom##)%20AND%20prenom_t:(##prenom##)%20AND%20recordtype_z:a&fl=ppn_z,affcourt_z,prenom_s,nom_s&start=0&rows=30&version=2.2', 'REST', 'json', 185, 1, 'alignement avec les Auteurs de IdRef ABES', false, 'IdRefAuteurs');
INSERT INTO public.alignement_source VALUES ('IdRefPersonnes', 'https://www.idref.fr/Sru/Solr?wt=json&q=persname_t:(##value##)&fl=ppn_z,affcourt_z,prenom_s,nom_s&start=0&rows=30&version=2.2', 'REST', 'json', 186, 1, 'alignement avec les Noms de personnes de IdRef ABES', false, 'IdRefPersonnes');
INSERT INTO public.alignement_source VALUES ('IdRefTitreUniforme', 'https://www.idref.fr/Sru/Solr?wt=json&version=2.2&start=&rows=100&indent=on&fl=id,ppn_z,affcourt_z&q=uniformtitle_t:(##value##)%20AND%20recordtype_z:f', 'REST', 'json', 187, 1, 'alignement avec les titres uniformes de IdRef ABES', false, 'IdRefTitreUniforme');
INSERT INTO public.alignement_source VALUES ('Getty_AAT', 'http://vocabsservices.getty.edu/AATService.asmx/AATGetTermMatch?term=##value##&logop=and&notes=', 'REST', 'xml', 189, 1, 'alignement avec le thésaurus du Getty AAT', false, 'Getty_AAT');
INSERT INTO public.alignement_source VALUES ('GeoNames', 'http://api.geonames.org/search?q=##value##&maxRows=10&style=FULL&lang=##lang##&username=opentheso', 'REST', 'xml', 190, 1, 'Alignement avec GeoNames', true, 'GeoNames');
INSERT INTO public.alignement_source VALUES ('Pactols', 'https://pactols.frantiq.fr/opentheso/api/search?q=##value##&lang=##lang##&theso=TH_1', 'REST', 'skos', 191, 1, 'Alignement avec PACTOLS', false, 'Opentheso');
INSERT INTO public.alignement_source VALUES ('Gemet', 'https://www.eionet.europa.eu/gemet/getConceptsMatchingKeyword?keyword=##value##&search_mode=3&thesaurus_uri=http://www.eionet.europa.eu/gemet/concept/&language=##lang##', 'REST', 'json', 192, 1, 'Alignement avec le thésaurus Gemet', false, 'Gemet');
INSERT INTO public.alignement_source VALUES ('Agrovoc', 'http://agrovoc.uniroma2.it/agrovoc/rest/v1/search/?query=##value##&lang=##lang##', 'REST', 'json', 193, 1, 'Alignement avec le thésaurus Agrovoc', false, 'Agrovoc');
INSERT INTO public.alignement_source VALUES ('Ontome', 'https://ontome.net/api/classes-type-descendants/label/##value##/json', 'REST', 'json', 196, 1, 'OntoME is a LARHRA application, developed and maintained by the Digital history research team', false, 'Ontome');
INSERT INTO public.alignement_source VALUES ('Wikidata', 'https://www.wikidata.org/w/api.php?action=wbsearchentities&language=##lang##&search=##value##&format=json&limit=10', 'REST', 'json', 195, 1, 'alignement avec le vocabulaire Wikidata REST', false, 'Wikidata_rest');


--
-- TOC entry 4415 (class 0 OID 192931)
-- Dependencies: 225
-- Data for Name: alignement_type; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.alignement_type VALUES (1, 'Equivalence exacte', '=EQ', 'exactMatch');
INSERT INTO public.alignement_type VALUES (2, 'Equivalence inexacte', '~EQ', 'closeMatch');
INSERT INTO public.alignement_type VALUES (3, 'Equivalence générique', 'EQB', 'broadMatch');
INSERT INTO public.alignement_type VALUES (4, 'Equivalence associative', 'EQR', 'relatedMatch');
INSERT INTO public.alignement_type VALUES (5, 'Equivalence spécifique', 'EQS', 'narrowMatch');


--
-- TOC entry 4416 (class 0 OID 192936)
-- Dependencies: 226
-- Data for Name: bt_type; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.bt_type VALUES (1, 'BT', 'Terme générique', 'Broader term');
INSERT INTO public.bt_type VALUES (2, 'BTG', 'Terme générique (generic)', 'Broader term (generic)');
INSERT INTO public.bt_type VALUES (3, 'BTP', 'Terme générique (partitive)', 'Broader term (partitive)');
INSERT INTO public.bt_type VALUES (4, 'BTI', 'Terme générique (instance)', 'Broader term (instance)');


--
-- TOC entry 4418 (class 0 OID 192942)
-- Dependencies: 228
-- Data for Name: candidat_messages; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4419 (class 0 OID 192948)
-- Dependencies: 229
-- Data for Name: candidat_status; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4420 (class 0 OID 192954)
-- Dependencies: 230
-- Data for Name: candidat_vote; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4422 (class 0 OID 192960)
-- Dependencies: 232
-- Data for Name: compound_equivalence; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4424 (class 0 OID 192966)
-- Dependencies: 234
-- Data for Name: concept; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4426 (class 0 OID 192981)
-- Dependencies: 236
-- Data for Name: concept_candidat; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4427 (class 0 OID 192990)
-- Dependencies: 237
-- Data for Name: concept_dcterms; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4428 (class 0 OID 192995)
-- Dependencies: 238
-- Data for Name: concept_facet; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4430 (class 0 OID 193001)
-- Dependencies: 240
-- Data for Name: concept_group; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4431 (class 0 OID 193010)
-- Dependencies: 241
-- Data for Name: concept_group_concept; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4433 (class 0 OID 193016)
-- Dependencies: 243
-- Data for Name: concept_group_historique; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4435 (class 0 OID 193024)
-- Dependencies: 245
-- Data for Name: concept_group_label; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4437 (class 0 OID 193033)
-- Dependencies: 247
-- Data for Name: concept_group_label_historique; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4438 (class 0 OID 193040)
-- Dependencies: 248
-- Data for Name: concept_group_type; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.concept_group_type VALUES ('MT', 'Microthesaurus', 'MicroThesaurus');
INSERT INTO public.concept_group_type VALUES ('G', 'Group', 'ConceptGroup');
INSERT INTO public.concept_group_type VALUES ('C', 'Collection', 'Collection');
INSERT INTO public.concept_group_type VALUES ('T', 'Theme', 'Theme');


--
-- TOC entry 4440 (class 0 OID 193046)
-- Dependencies: 250
-- Data for Name: concept_historique; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4441 (class 0 OID 193054)
-- Dependencies: 251
-- Data for Name: concept_replacedby; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4442 (class 0 OID 193060)
-- Dependencies: 252
-- Data for Name: concept_term_candidat; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4443 (class 0 OID 193065)
-- Dependencies: 253
-- Data for Name: concept_type; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.concept_type VALUES ('concept', 'concept', 'concept', false, 'all');
INSERT INTO public.concept_type VALUES ('people', 'personne', 'people', false, 'all');
INSERT INTO public.concept_type VALUES ('period', 'période', 'period', false, 'all');
INSERT INTO public.concept_type VALUES ('place', 'lieu', 'place', false, 'all');
INSERT INTO public.concept_type VALUES ('qualifier', 'qualificatif', 'qualifier', false, 'all');
INSERT INTO public.concept_type VALUES ('attribute', 'attribut', 'attribute', false, 'all');
INSERT INTO public.concept_type VALUES ('attitude', 'attitude', 'attitude', false, 'all');


--
-- TOC entry 4444 (class 0 OID 193072)
-- Dependencies: 254
-- Data for Name: copyright; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4445 (class 0 OID 193077)
-- Dependencies: 255
-- Data for Name: corpus_link; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4446 (class 0 OID 193084)
-- Dependencies: 256
-- Data for Name: custom_concept_attribute; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4447 (class 0 OID 193089)
-- Dependencies: 257
-- Data for Name: custom_term_attribute; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4448 (class 0 OID 193094)
-- Dependencies: 258
-- Data for Name: external_images; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4450 (class 0 OID 193101)
-- Dependencies: 260
-- Data for Name: external_resources; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4452 (class 0 OID 193108)
-- Dependencies: 262
-- Data for Name: gps; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4455 (class 0 OID 193115)
-- Dependencies: 265
-- Data for Name: graph_view; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4456 (class 0 OID 193121)
-- Dependencies: 266
-- Data for Name: graph_view_exported_concept_branch; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4459 (class 0 OID 193128)
-- Dependencies: 269
-- Data for Name: hierarchical_relationship; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4460 (class 0 OID 193133)
-- Dependencies: 270
-- Data for Name: hierarchical_relationship_historique; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4461 (class 0 OID 193139)
-- Dependencies: 271
-- Data for Name: homepage; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.homepage VALUES ('<p>Help and tutorials : <a href="https://opentheso.hypotheses.org" rel="noopener noreferrer" target="_blank" style="color: blue;">https://opentheso.hypotheses.org</a></p><p><strong style="color: rgb(230, 0, 0);">!!!!! To get started, select a thesaurus in the upper right !!!!!</strong></p><p>Opentheso is distributed under a free French law license compatible with the license <a href="http://www.gnu.org/copyleft/gpl.html" rel="noopener noreferrer" target="_blank" style="color: blue;">GNU GPL</a></p><p>It is a multilingual thesaurus manager, developed by the Technological Platform <a href="https://www.mom.fr/plateformes-technologiques/web-semantique-et-thesauri" rel="noopener noreferrer" target="_blank" style="color: blue;">WST</a> (Semantic Web &amp; Thesauri) located at <a href="https://www.mom.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">MOM</a></p><p>in partnership with the <a href="http://www.frantiq.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">GDS-FRANTIQ</a></p><p>&nbsp;</p><p><span style="color: black;">Designer : Brann Etienne</span><strong style="color: black;"> (</strong><a href="http://ithaqstudio.com/" rel="noopener noreferrer" target="_blank" style="color: rgb(149, 79, 114);"><strong>ithaqstudio.com</strong></a><strong style="color: black;">) </strong></p><p>Design integrator : Miled Rousset</p><p>&nbsp;</p><p>The development of Opentheso is supported in part by the consortium <a href="http://masa.hypotheses.org/" rel="noopener noreferrer" target="_blank" style="color: blue;">MASA </a>(Memory of Archaeologists and Archaeological Sites) of the <a href="http://www.huma-num.fr/" rel="noopener noreferrer" target="_blank" style="color: blue;">TGIR Huma-Num.</a></p><p>Project Manager : <strong>Miled Rousset</strong></p><p>Development : <strong>Miled Rousset, Firas Gabsi, Emmanuelle Perrin, Prudham Jean-Marc, Quincy Mbape Eyoke, Antonio Perez, Carole Bonfré</strong></p><p>Partnership, testing and expertise : <strong>The teams of the network </strong><a href="http://www.frantiq.fr" rel="noopener noreferrer" target="_blank" style="color: blue;"><strong>Frantiq</strong></a> and in particular the group <a href="https://www.frantiq.fr/frantiq/organisation/groupes-de-travail-et-projets/pactols-opentheso/" rel="noopener noreferrer" target="_blank" style="color: blue;">PACTOLS</a>.</p><p>The development was carried out with the following technologies :</p><ul><li>PostgreSQL for the database</li><li>Java for the API and business module</li><li>JSF2 and PrimeFaces for the graphic part</li></ul><p>&nbsp;</p><p><strong>Opentheso</strong> is based on the project <a href="http://ark.mom.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">Arkéo</a> of the MOM to generate ark type identifiers <a href="http://fr.wikipedia.org/wiki/Archival_Resource_Key" rel="noopener noreferrer" target="_blank" style="color: blue;">ARK</a></p><p>Partners :</p><ul><li><a href="http://www.cnrs.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">CNRS</a></li><li><a href="http://www.mom.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">MOM</a></li><li><a href="http://www.frantiq.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">Frantiq</a></li><li><a href="http://masa.hypotheses.org/" rel="noopener noreferrer" target="_blank" style="color: blue;">MASA</a></li><li><a href="http://www.huma-num.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">Huma-Num</a></li></ul>', 'en');
INSERT INTO public.homepage VALUES ('<p>Aide et tutoriels : <a href="https://opentheso.hypotheses.org" rel="noopener noreferrer" target="_blank" style="color: blue;">https://opentheso.hypotheses.org</a></p><p><strong style="color: rgb(230, 0, 0);">!!!!! Pour commencer, sélectionnez un thésaurus en haut à gauche !!!!!</strong></p><p>Opentheso est distribué en licence libre de droit français compatible avec la licence <a href="http://www.gnu.org/copyleft/gpl.html" rel="noopener noreferrer" target="_blank" style="color: blue;">GNU GPL</a></p><p>C''est un gestionnaire de thesaurus multilingue, développé par la plateforme Technologique <a href="https://www.mom.fr/plateformes-technologiques/web-semantique-et-thesauri" rel="noopener noreferrer" target="_blank" style="color: blue;">WST</a> (Web Sémantique &amp; Thesauri) située à la <a href="https://www.mom.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">MOM</a></p><p>en partenariat avec le <a href="http://www.frantiq.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">GDS-FRANTIQ</a></p><p>&nbsp;</p><p><span style="color: black;">Designer : Brann Etienne</span><strong style="color: black;"> (</strong><a href="http://ithaqstudio.com/" rel="noopener noreferrer" target="_blank" style="color: rgb(149, 79, 114);"><strong>ithaqstudio.com</strong></a><strong style="color: black;">) </strong></p><p>Intégrateur du design : Miled Rousset</p><p>&nbsp;</p><p>Le développement d''Opentheso est soutenu en partie par le Consortium <a href="http://masa.hypotheses.org/" rel="noopener noreferrer" target="_blank" style="color: blue;">MASA </a>(Mémoire des archéologues et des Sites Archéologiques) de la <a href="http://www.huma-num.fr/" rel="noopener noreferrer" target="_blank" style="color: blue;">TGIR Huma-Num.</a></p><p>Chef de Projet : <strong>Miled Rousset</strong></p><p>Développement : <strong>Miled Rousset, Firas Gabsi, Emmanuelle Perrin, Prudham Jean-Marc, Quincy Mbape Eyoke, Antonio Perez, Carole Bonfré</strong></p><p>Partenariat, test et expertise : <strong>Les équipes du réseau </strong><a href="http://www.frantiq.fr" rel="noopener noreferrer" target="_blank" style="color: blue;"><strong>Frantiq</strong></a> et en particulier le groupe <a href="https://www.frantiq.fr/frantiq/organisation/groupes-de-travail-et-projets/pactols-opentheso/" rel="noopener noreferrer" target="_blank" style="color: blue;">PACTOLS</a>.</p><p>Le développement a été réalisé avec les technologies suivantes :</p><ul><li>PostgreSQL pour la base des données</li><li>Java pour le module API et module métier</li><li>JSF2 et PrimeFaces pour la partie graphique</li></ul><p>&nbsp;</p><p><strong>Opentheso</strong> s''appuie sur le projet <a href="http://ark.mom.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">Arkéo</a> de la MOM pour générer des identifiants type <a href="http://fr.wikipedia.org/wiki/Archival_Resource_Key" rel="noopener noreferrer" target="_blank" style="color: blue;">ARK</a></p><p>Partenaires :</p><ul><li><a href="http://www.cnrs.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">CNRS</a></li><li><a href="http://www.mom.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">MOM</a></li><li><a href="http://www.frantiq.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">Frantiq</a></li><li><a href="http://masa.hypotheses.org/" rel="noopener noreferrer" target="_blank" style="color: blue;">MASA</a></li><li><a href="http://www.huma-num.fr" rel="noopener noreferrer" target="_blank" style="color: blue;">Huma-Num</a></li></ul>', 'fr');


--
-- TOC entry 4462 (class 0 OID 193144)
-- Dependencies: 272
-- Data for Name: info; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4464 (class 0 OID 193150)
-- Dependencies: 274
-- Data for Name: languages_iso639; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.languages_iso639 VALUES ('cr', 'cre', 'Cree', 'cree', 32, NULL);
INSERT INTO public.languages_iso639 VALUES ('ie', 'ile', 'Interlingue; Occidental', 'interlingue', 71, NULL);
INSERT INTO public.languages_iso639 VALUES ('zh', 'chi (B)
zho (T)', 'Chinese', 'chinois', 28, 'cn');
INSERT INTO public.languages_iso639 VALUES ('cs', 'cze (B)
ces (T)', 'Czech', 'tchèque', 34, 'cz');
INSERT INTO public.languages_iso639 VALUES ('da', 'dan', 'Danish', 'danois', 35, 'dk');
INSERT INTO public.languages_iso639 VALUES ('sq', 'alb (B)
sqi (T)', 'Albanian', 'albanais', 6, 'al');
INSERT INTO public.languages_iso639 VALUES ('ar', 'ara', 'Arabic', 'arabe', 8, 'dad');
INSERT INTO public.languages_iso639 VALUES ('be', 'bel', 'Belarusian', 'biélorusse', 18, 'by');
INSERT INTO public.languages_iso639 VALUES ('bs', 'bos', 'Bosnian', 'bosniaque', 22, 'ba');
INSERT INTO public.languages_iso639 VALUES ('bg', 'bul', 'Bulgarian', 'bulgare', 24, 'bg');
INSERT INTO public.languages_iso639 VALUES ('ko', 'kor', 'Korean', 'coréen', 88, 'kr');
INSERT INTO public.languages_iso639 VALUES ('lv', 'lav', 'Latvian', 'letton', 93, 'lv');
INSERT INTO public.languages_iso639 VALUES ('fa', 'per (B)
fas (T)', 'Persian', 'persan', 126, 'ir');
INSERT INTO public.languages_iso639 VALUES ('ga', 'gle', 'Irish', 'irlandais', 52, 'ie');
INSERT INTO public.languages_iso639 VALUES ('hi', 'hin', 'Hindi', 'hindi', 61, 'in');
INSERT INTO public.languages_iso639 VALUES ('no', 'nor', 'Norwegian', 'norvégien', 118, 'no');
INSERT INTO public.languages_iso639 VALUES ('cy', 'wel (B)
cym (T)', 'Welsh', 'gallois', 33, 'gb-wls');
INSERT INTO public.languages_iso639 VALUES ('dv', 'div', 'Divehi; Dhivehi; Maldivian', 'maldivien', 37, 'mv');
INSERT INTO public.languages_iso639 VALUES ('dz', 'dzo', 'Dzongkha', 'dzongkha', 38, 'bt');
INSERT INTO public.languages_iso639 VALUES ('ak', 'aka', 'Akan', 'akan', 5, 'gh');
INSERT INTO public.languages_iso639 VALUES ('av', 'ava', 'Avaric', 'avar', 11, 'ge');
INSERT INTO public.languages_iso639 VALUES ('ae', 'ave', 'Avestan', 'avestique', 12, 'in');
INSERT INTO public.languages_iso639 VALUES ('ay', 'aym', 'Aymara', 'aymara', 13, 'bo');
INSERT INTO public.languages_iso639 VALUES ('az', 'aze', 'Azerbaijani', 'azéri', 14, 'az');
INSERT INTO public.languages_iso639 VALUES ('ba', 'bak', 'Bashkir', 'bachkir', 15, 'ru');
INSERT INTO public.languages_iso639 VALUES ('bm', 'bam', 'Bambara', 'bambara', 16, 'ml');
INSERT INTO public.languages_iso639 VALUES ('nl', 'dut (B)
nld (T)', 'Dutch; Flemish', 'néerlandais; flamand', 116, 'nl');
INSERT INTO public.languages_iso639 VALUES ('he', 'heb', 'Hebrew', 'hébreu', 59, 'il');
INSERT INTO public.languages_iso639 VALUES ('aa', 'aar', 'Afar', 'afar', 2, 'et');
INSERT INTO public.languages_iso639 VALUES ('ab', 'abk', 'Abkhazian', 'abkhaze', 3, 'ge');
INSERT INTO public.languages_iso639 VALUES ('af', 'afr', 'Afrikaans', 'afrikaans', 4, 'za');
INSERT INTO public.languages_iso639 VALUES ('am', 'amh', 'Amharic', 'amharique', 7, 'et');
INSERT INTO public.languages_iso639 VALUES ('an', 'arg', 'Aragonese', 'aragonais', 9, 'es');
INSERT INTO public.languages_iso639 VALUES ('as', 'asm', 'Assamese', 'assamais', 10, 'in');
INSERT INTO public.languages_iso639 VALUES ('eu', 'baq (B)
eus (T)', 'Basque', 'basque', 17, 'es');
INSERT INTO public.languages_iso639 VALUES ('bn', 'ben', 'Bengali', 'bengali', 19, 'bd');
INSERT INTO public.languages_iso639 VALUES ('lo', 'lao', 'Lao', 'lao', 91, 'la');
INSERT INTO public.languages_iso639 VALUES ('eo', 'epo', 'Esperanto', 'espéranto', 41, 'ca');
INSERT INTO public.languages_iso639 VALUES ('ee', 'ewe', 'Ewe', 'éwé', 43, 'gh');
INSERT INTO public.languages_iso639 VALUES ('fo', 'fao', 'Faroese', 'féroïen', 44, 'dk');
INSERT INTO public.languages_iso639 VALUES ('fi', 'fin', 'Finnish', 'finnois', 46, 'fi');
INSERT INTO public.languages_iso639 VALUES ('fy', 'fry', 'Western Frisian', 'frison occidental', 48, 'nl');
INSERT INTO public.languages_iso639 VALUES ('ff', 'ful', 'Fulah', 'peul', 49, 'sn');
INSERT INTO public.languages_iso639 VALUES ('ka', 'geo (B)
kat (T)', 'Georgian', 'géorgien', 50, 'ge');
INSERT INTO public.languages_iso639 VALUES ('kn', 'kan', 'Kannada', 'kannada', 78, 'in');
INSERT INTO public.languages_iso639 VALUES ('ks', 'kas', 'Kashmiri', 'kashmiri', 79, 'in');
INSERT INTO public.languages_iso639 VALUES ('kr', 'kau', 'Kanuri', 'kanouri', 80, 'ne');
INSERT INTO public.languages_iso639 VALUES ('kk', 'kaz', 'Kazakh', 'kazakh', 81, 'kz');
INSERT INTO public.languages_iso639 VALUES ('km', 'khm', 'Central Khmer', 'khmer central', 82, 'kh');
INSERT INTO public.languages_iso639 VALUES ('ki', 'kik', 'Kikuyu; Gikuyu', 'kikuyu', 83, 'cf');
INSERT INTO public.languages_iso639 VALUES ('kv', 'kom', 'Komi', 'kom', 86, 'cm');
INSERT INTO public.languages_iso639 VALUES ('kg', 'kon', 'Kongo', 'kongo', 87, 'cd');
INSERT INTO public.languages_iso639 VALUES ('kj', 'kua', 'Kuanyama; Kwanyama', 'kuanyama; kwanyama', 89, 'ao');
INSERT INTO public.languages_iso639 VALUES ('ku', 'kur', 'Kurdish', 'kurde', 90, 'tr');
INSERT INTO public.languages_iso639 VALUES ('hz', 'her', 'Herero', 'herero', 60, 'ao');
INSERT INTO public.languages_iso639 VALUES ('gl', 'glg', 'Galician', 'galicien', 53, 'es');
INSERT INTO public.languages_iso639 VALUES ('gv', 'glv', 'Manx', 'manx; mannois', 54, 'im');
INSERT INTO public.languages_iso639 VALUES ('gn', 'grn', 'Guarani', 'guarani', 55, 'py');
INSERT INTO public.languages_iso639 VALUES ('gu', 'guj', 'Gujarati', 'goudjrati', 56, 'in');
INSERT INTO public.languages_iso639 VALUES ('ht', 'hat', 'Haitian; Haitian Creole', 'haïtien; créole haïtien', 57, 'ht');
INSERT INTO public.languages_iso639 VALUES ('ha', 'hau', 'Hausa', 'haoussa', 58, 'gh');
INSERT INTO public.languages_iso639 VALUES ('ho', 'hmo', 'Hiri Motu', 'hiri motu', 62, 'pg');
INSERT INTO public.languages_iso639 VALUES ('hr', 'hrv', 'Croatian', 'croate', 63, 'hr');
INSERT INTO public.languages_iso639 VALUES ('hu', 'hun', 'Hungarian', 'hongrois', 64, 'hu');
INSERT INTO public.languages_iso639 VALUES ('hy', 'arm (B)
hye (T)', 'Armenian', 'arménien', 65, 'am');
INSERT INTO public.languages_iso639 VALUES ('ig', 'ibo', 'Igbo', 'igbo', 66, 'ng');
INSERT INTO public.languages_iso639 VALUES ('io', 'ido', 'Ido', 'ido', 68, 'pg');
INSERT INTO public.languages_iso639 VALUES ('jv', 'jav', 'Javanese', 'javanais', 75, 'fr');
INSERT INTO public.languages_iso639 VALUES ('os', 'oss', 'Ossetian; Ossetic', 'ossète', 124, 'ru');
INSERT INTO public.languages_iso639 VALUES ('pi', 'pli', 'Pali', 'pali', 127, 'in');
INSERT INTO public.languages_iso639 VALUES ('ky', 'kir', 'Kirghiz; Kyrgyz', 'kirghiz', 85, 'kg');
INSERT INTO public.languages_iso639 VALUES ('mk', 'mac (B)
mkd (T)', 'Macedonian', 'macédonien', 100, 'mk');
INSERT INTO public.languages_iso639 VALUES ('mh', 'mah', 'Marshallese', 'marshall', 101, 'mh');
INSERT INTO public.languages_iso639 VALUES ('ml', 'mal', 'Malayalam', 'malayalam', 102, 'in');
INSERT INTO public.languages_iso639 VALUES ('ms', 'may (B)
msa (T)', 'Malay', 'malais', 104, 'my');
INSERT INTO public.languages_iso639 VALUES ('mg', 'mlg', 'Malagasy', 'malgache', 105, 'mg');
INSERT INTO public.languages_iso639 VALUES ('mi', 'mao (B)
mri (T)', 'Maori', 'maori', 108, 'nz');
INSERT INTO public.languages_iso639 VALUES ('my', 'bur (B)
mya (T)', 'Burmese', 'birman', 109, 'mm');
INSERT INTO public.languages_iso639 VALUES ('nv', 'nav', 'Navajo; Navaho', 'navaho', 111, 'mx');
INSERT INTO public.languages_iso639 VALUES ('nb', 'nob', 'Bokmål, Norwegian; Norwegian Bokmål', 'norvégien bokmål', 117, 'no');
INSERT INTO public.languages_iso639 VALUES ('ny', 'nya', 'Chichewa; Chewa; Nyanja', 'chichewa; chewa; nyanja', 119, 'mw');
INSERT INTO public.languages_iso639 VALUES ('pa', 'pan', 'Panjabi; Punjabi', 'pendjabi', 125, 'in');
INSERT INTO public.languages_iso639 VALUES ('lu', 'lub', 'Luba-Katanga', 'luba-katanga', 98, 'cg');
INSERT INTO public.languages_iso639 VALUES ('lg', 'lug', 'Ganda', 'ganda', 99, 'ug');
INSERT INTO public.languages_iso639 VALUES ('ik', 'ipk', 'Inupiaq', 'inupiaq', 73, 'us');
INSERT INTO public.languages_iso639 VALUES ('nr', 'nbl', 'Ndebele, South; South Ndebele', 'ndébélé du Sud', 112, 'za');
INSERT INTO public.languages_iso639 VALUES ('oj', 'oji', 'Ojibwa', 'ojibwa', 121, 'ca');
INSERT INTO public.languages_iso639 VALUES ('or', 'ori', 'Oriya', 'oriya', 122, 'in');
INSERT INTO public.languages_iso639 VALUES ('na', 'nau', 'Nauru', 'nauruan', 110, 'nr');
INSERT INTO public.languages_iso639 VALUES ('ln', 'lin', 'Lingala', 'lingala', 95, 'cd');
INSERT INTO public.languages_iso639 VALUES ('li', 'lim', 'Limburgan; Limburger; Limburgish', 'limbourgeois', 94, 'nl');
INSERT INTO public.languages_iso639 VALUES ('mr', 'mar', 'Marathi', 'marathe', 103, 'in');
INSERT INTO public.languages_iso639 VALUES ('kl', 'kal', 'Kalaallisut; Greenlandic', 'groenlandais', 77, 'dk');
INSERT INTO public.languages_iso639 VALUES ('iu', 'iku', 'Inuktitut', 'inuktitut', 70, 'ca');
INSERT INTO public.languages_iso639 VALUES ('nd', 'nde', 'Ndebele, North; North Ndebele', 'ndébélé du Nord', 113, 'zw');
INSERT INTO public.languages_iso639 VALUES ('ng', 'ndo', 'Ndonga', 'ndonga', 114, 'na');
INSERT INTO public.languages_iso639 VALUES ('om', 'orm', 'Oromo', 'galla', 123, 'ke');
INSERT INTO public.languages_iso639 VALUES ('ii', 'iii', 'Sichuan Yi; Nuosu', 'yi de Sichuan', 69, 'cn');
INSERT INTO public.languages_iso639 VALUES ('oc', 'oci', 'Occitan (post 1500)', 'occitan (après 1500)', 120, 'fn');
INSERT INTO public.languages_iso639 VALUES ('gd', 'gla', 'Gaelic; Scottish Gaelic', 'gaélique; gaélique écossais', 51, 'ie');
INSERT INTO public.languages_iso639 VALUES ('en', 'eng', 'English', 'anglais', 40, 'gb');
INSERT INTO public.languages_iso639 VALUES ('iso', 'iso', 'norme ISO 233-2 (1993)', 'norme ISO 233-2 (1993)', 187, NULL);
INSERT INTO public.languages_iso639 VALUES ('ala', 'ala', 'ALA-LC Romanization Table (American Library Association-Library of Congress)', 'ALA-LC)', 188, NULL);
INSERT INTO public.languages_iso639 VALUES ('de', 'ger (B)
deu (T)', 'German', 'allemand', 36, 'de');
INSERT INTO public.languages_iso639 VALUES ('fr', 'fre (B)
fra (T)', 'French', 'français', 47, 'fr');
INSERT INTO public.languages_iso639 VALUES ('mt', 'mlt', 'Maltese', 'maltais', 106, 'mt');
INSERT INTO public.languages_iso639 VALUES ('mn', 'mon', 'Mongolian', 'mongol', 107, 'mn');
INSERT INTO public.languages_iso639 VALUES ('ne', 'nep', 'Nepali', 'népalais', 115, 'np');
INSERT INTO public.languages_iso639 VALUES ('et', 'est', 'Estonian', 'estonien', 42, 'est');
INSERT INTO public.languages_iso639 VALUES ('fj', 'fij', 'Fijian', 'fidjien', 45, 'fj');
INSERT INTO public.languages_iso639 VALUES ('el', 'gre (B)
ell (T)', 'Greek, Modern (1453-)', 'grec moderne (après 1453)', 39, 'gr');
INSERT INTO public.languages_iso639 VALUES ('is', 'ice (B)
isl (T)', 'Icelandic', 'islandais', 67, 'is');
INSERT INTO public.languages_iso639 VALUES ('id', 'ind', 'Indonesian', 'indonésien', 72, 'id');
INSERT INTO public.languages_iso639 VALUES ('it', 'ita', 'Italian', 'italien', 74, 'it');
INSERT INTO public.languages_iso639 VALUES ('ja', 'jpn', 'Japanese', 'japonais', 76, 'jp');
INSERT INTO public.languages_iso639 VALUES ('rw', 'kin', 'Kinyarwanda', 'rwanda', 84, 'rw');
INSERT INTO public.languages_iso639 VALUES ('pt', 'por', 'Portuguese', 'portugais', 129, 'pt');
INSERT INTO public.languages_iso639 VALUES ('ru', 'rus', 'Russian', 'russe', 135, 'ru');
INSERT INTO public.languages_iso639 VALUES ('sk', 'slo (B)
slk (T)', 'Slovak', 'slovaque', 139, 'sk');
INSERT INTO public.languages_iso639 VALUES ('qu', 'que', 'Quechua', 'quechua', 131, 'pe');
INSERT INTO public.languages_iso639 VALUES ('rm', 'roh', 'Romansh', 'romanche', 132, 'ro');
INSERT INTO public.languages_iso639 VALUES ('ro', 'rum (B)
ron (T)', 'Romanian; Moldavian; Moldovan', 'roumain; moldave', 133, 'ro');
INSERT INTO public.languages_iso639 VALUES ('sl', 'slv', 'Slovenian', 'slovène', 140, 'si');
INSERT INTO public.languages_iso639 VALUES ('so', 'som', 'Somali', 'somali', 145, 'so');
INSERT INTO public.languages_iso639 VALUES ('sv', 'swe', 'Swedish', 'suédois', 153, 'se');
INSERT INTO public.languages_iso639 VALUES ('th', 'tha', 'Thai', 'thaï', 160, 'th');
INSERT INTO public.languages_iso639 VALUES ('mul', 'mul', 'multiple langages', 'multiple langages', 189, NULL);
INSERT INTO public.languages_iso639 VALUES ('to', 'ton', 'Tonga (Tonga Islands)', 'tongan (Îles Tonga)', 163, 'to');
INSERT INTO public.languages_iso639 VALUES ('uk', 'ukr', 'Ukrainian', 'ukrainien', 170, 'ua');
INSERT INTO public.languages_iso639 VALUES ('vi', 'vie', 'Vietnamese', 'vietnamien', 174, 'vn');
INSERT INTO public.languages_iso639 VALUES ('nn', 'nno', 'Norwegian Nynorsk; Nynorsk, Norwegian', 'norvégien nynorsk', 185, 'no');
INSERT INTO public.languages_iso639 VALUES ('gr', 'grc', 'Greek, Ancient (to 1453)', 'grec ancien (jusqu''à 1453)', 186, 'gr');
INSERT INTO public.languages_iso639 VALUES ('fro', 'fro', 'Old French (842—ca. 1400)', 'ancien français (842-environ 1400)', 190, 'fr');
INSERT INTO public.languages_iso639 VALUES ('zh-Hans', 'zh-Hans', 'chinese (simplified)', 'chinois (simplifié)', 191, 'cn');
INSERT INTO public.languages_iso639 VALUES ('zh-Hant', 'zh-Hant', 'chinese (traditional)', 'chinois (traditionnel)', 192, 'cn');
INSERT INTO public.languages_iso639 VALUES ('zh-Latn-pinyin', 'zh-Latn-pinyin', 'chinese (pinyin)', 'chinois (pinyin)', 193, 'cn');
INSERT INTO public.languages_iso639 VALUES ('pl', 'pol', 'Polish', 'polonais', 128, 'pl');
INSERT INTO public.languages_iso639 VALUES ('ps', 'pus', 'Pushto; Pashto', 'pachto', 130, 'af');
INSERT INTO public.languages_iso639 VALUES ('rn', 'run', 'Rundi', 'rundi', 134, 'BI');
INSERT INTO public.languages_iso639 VALUES ('sg', 'sag', 'Sango', 'sango', 136, 'cf');
INSERT INTO public.languages_iso639 VALUES ('sa', 'san', 'Sanskrit', 'sanskrit', 137, 'in');
INSERT INTO public.languages_iso639 VALUES ('si', 'sin', 'Sinhala; Sinhalese', 'singhalais', 138, 'lk');
INSERT INTO public.languages_iso639 VALUES ('se', 'sme', 'Northern Sami', 'sami du Nord', 141, 'no');
INSERT INTO public.languages_iso639 VALUES ('sm', 'smo', 'Samoan', 'samoan', 142, 'pf');
INSERT INTO public.languages_iso639 VALUES ('sn', 'sna', 'Shona', 'shona', 143, 'zw');
INSERT INTO public.languages_iso639 VALUES ('sd', 'snd', 'Sindhi', 'sindhi', 144, 'pk');
INSERT INTO public.languages_iso639 VALUES ('es', 'spa', 'Spanish; Castilian', 'espagnol; castillan', 147, 'es');
INSERT INTO public.languages_iso639 VALUES ('sc', 'srd', 'Sardinian', 'sarde', 148, 'it');
INSERT INTO public.languages_iso639 VALUES ('sr', 'srp', 'Serbian', 'serbe', 149, 'rs');
INSERT INTO public.languages_iso639 VALUES ('ss', 'ssw', 'Swati', 'swati', 150, 'za');
INSERT INTO public.languages_iso639 VALUES ('su', 'sun', 'Sundanese', 'soundanais', 151, 'pf');
INSERT INTO public.languages_iso639 VALUES ('sw', 'swa', 'Swahili', 'swahili', 152, 'tz');
INSERT INTO public.languages_iso639 VALUES ('ty', 'tah', 'Tahitian', 'tahitien', 154, 'pf');
INSERT INTO public.languages_iso639 VALUES ('ta', 'tam', 'Tamil', 'tamoul', 155, 'in');
INSERT INTO public.languages_iso639 VALUES ('tt', 'tat', 'Tatar', 'tatar', 156, 'ru');
INSERT INTO public.languages_iso639 VALUES ('tr', 'tur', 'Turkish', 'turc', 167, 'tr');
INSERT INTO public.languages_iso639 VALUES ('ur', 'urd', 'Urdu', 'ourdou', 171, 'in');
INSERT INTO public.languages_iso639 VALUES ('uz', 'uzb', 'Uzbek', 'ouszbek', 172, 'uz');
INSERT INTO public.languages_iso639 VALUES ('ve', 'ven', 'Venda', 'venda', 173, 'za');
INSERT INTO public.languages_iso639 VALUES ('vo', 'vol', 'Volapük', 'volapük', 175, 'de');
INSERT INTO public.languages_iso639 VALUES ('wa', 'wln', 'Walloon', 'wallon', 176, 'be');
INSERT INTO public.languages_iso639 VALUES ('wo', 'wol', 'Wolof', 'wolof', 177, 'sn');
INSERT INTO public.languages_iso639 VALUES ('zu', 'zul', 'Zulu', 'zoulou', 182, 'za');
INSERT INTO public.languages_iso639 VALUES ('te', 'tel', 'Telugu', 'télougou', 157, 'in');
INSERT INTO public.languages_iso639 VALUES ('tg', 'tgk', 'Tajik', 'tadjik', 158, 'tj');
INSERT INTO public.languages_iso639 VALUES ('tl', 'tgl', 'Tagalog', 'tagalog', 159, 'ph');
INSERT INTO public.languages_iso639 VALUES ('ti', 'tir', 'Tigrinya', 'tigrigna', 162, 'et');
INSERT INTO public.languages_iso639 VALUES ('tn', 'tsn', 'Tswana', 'tswana', 164, 'za');
INSERT INTO public.languages_iso639 VALUES ('ts', 'tso', 'Tsonga', 'tsonga', 165, 'za');
INSERT INTO public.languages_iso639 VALUES ('tk', 'tuk', 'Turkmen', 'turkmène', 166, 'tm');
INSERT INTO public.languages_iso639 VALUES ('tw', 'twi', 'Twi', 'twi', 168, 'gh');
INSERT INTO public.languages_iso639 VALUES ('ug', 'uig', 'Uighur; Uyghur', 'ouïgour', 169, 'tr');
INSERT INTO public.languages_iso639 VALUES ('xh', 'xho', 'Xhosa', 'xhosa', 178, 'za');
INSERT INTO public.languages_iso639 VALUES ('yi', 'yid', 'Yiddish', 'yiddish', 179, 'in');
INSERT INTO public.languages_iso639 VALUES ('yo', 'yor', 'Yoruba', 'yoruba', 180, 'cg');
INSERT INTO public.languages_iso639 VALUES ('bh', 'bih', 'Bihari languages', 'langues biharis', 20, 'np');
INSERT INTO public.languages_iso639 VALUES ('bi', 'bis', 'Bislama', 'bichlamar', 21, 'vu');
INSERT INTO public.languages_iso639 VALUES ('br', 'bre', 'Breton', 'breton', 23, 'fr');
INSERT INTO public.languages_iso639 VALUES ('ca', 'cat', 'Catalan; Valencian', 'catalan; valencien', 25, 'es');
INSERT INTO public.languages_iso639 VALUES ('ch', 'cha', 'Chamorro', 'chamorro', 26, 'us');
INSERT INTO public.languages_iso639 VALUES ('ce', 'che', 'Chechen', 'tchétchène', 27, 'ru');
INSERT INTO public.languages_iso639 VALUES ('cv', 'chv', 'Chuvash', 'tchouvache', 29, 'tr');
INSERT INTO public.languages_iso639 VALUES ('kw', 'cor', 'Cornish', 'cornique', 30, 'gb');
INSERT INTO public.languages_iso639 VALUES ('co', 'cos', 'Corsican', 'corse', 31, 'fr');
INSERT INTO public.languages_iso639 VALUES ('la', 'lat', 'Latin', 'latin', 92, 'va');
INSERT INTO public.languages_iso639 VALUES ('lt', 'lit', 'Lithuanian', 'lituanien', 96, 'lt');
INSERT INTO public.languages_iso639 VALUES ('lb', 'ltz', 'Luxembourgish; Letzeburgesch', 'luxembourgeois', 97, 'lu');
INSERT INTO public.languages_iso639 VALUES ('bo', 'tib (B)
bod (T)', 'Tibetan', 'tibétain', 161, 'tibet');
INSERT INTO public.languages_iso639 VALUES ('za', 'zha', 'Zhuang; Chuang', 'zhuang; chuang', 181, 'cn');
INSERT INTO public.languages_iso639 VALUES ('bo-x-ewts', 'bo-x-ewts', 'tibetan (ewts)', 'tibétain (ewts)', 194, 'tibet');
INSERT INTO public.languages_iso639 VALUES ('cu', 'chu', 'Church Slavic; Old Slavonic; Church Slavonic; Old Bulgarian; Old Church Slavonic', 'vieux slave; vieux bulgare', 183, 'bg');
INSERT INTO public.languages_iso639 VALUES ('st', 'sot', 'Sotho, Southern', 'sotho du Sud', 146, 'za');
INSERT INTO public.languages_iso639 VALUES ('ia', 'ina', 'Interlingua (International Auxiliary Language Association)', 'interlingua', 184, NULL);
INSERT INTO public.languages_iso639 VALUES ('metadata', 'Metadata', 'métadonnées', 'Metadata', 2000, NULL);


--
-- TOC entry 4466 (class 0 OID 193157)
-- Dependencies: 276
-- Data for Name: node_label; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4467 (class 0 OID 193165)
-- Dependencies: 277
-- Data for Name: non_preferred_term; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4468 (class 0 OID 193173)
-- Dependencies: 278
-- Data for Name: non_preferred_term_historique; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4471 (class 0 OID 193182)
-- Dependencies: 281
-- Data for Name: note; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4473 (class 0 OID 193191)
-- Dependencies: 283
-- Data for Name: note_historique; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4474 (class 0 OID 193198)
-- Dependencies: 284
-- Data for Name: note_type; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.note_type VALUES ('note', false, true, 'Note', 'Note');
INSERT INTO public.note_type VALUES ('historyNote', true, true, 'Note historique', 'History note');
INSERT INTO public.note_type VALUES ('scopeNote', false, true, 'Note d''application', 'Scope note');
INSERT INTO public.note_type VALUES ('example', true, false, 'Exemple', 'Example');
INSERT INTO public.note_type VALUES ('editorialNote', true, false, 'Note éditoriale', 'Editorial note');
INSERT INTO public.note_type VALUES ('definition', true, false, 'Définition', 'Definition');
INSERT INTO public.note_type VALUES ('changeNote', true, false, 'Note de changement', 'Change note');


--
-- TOC entry 4475 (class 0 OID 193204)
-- Dependencies: 285
-- Data for Name: nt_type; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.nt_type VALUES (1, 'NT', 'Term spécifique', 'Narrower term');
INSERT INTO public.nt_type VALUES (2, 'NTG', 'Term spécifique (generic)', 'Narrower term (generic)');
INSERT INTO public.nt_type VALUES (3, 'NTP', 'Term spécifique (partitive)', 'Narrower term (partitive)');
INSERT INTO public.nt_type VALUES (4, 'NTI', 'Term spécifique (instantial)', 'Narrower term (instantial)');


--
-- TOC entry 4523 (class 0 OID 193763)
-- Dependencies: 333
-- Data for Name: password_reset_token; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4476 (class 0 OID 193209)
-- Dependencies: 286
-- Data for Name: permuted; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4478 (class 0 OID 193215)
-- Dependencies: 288
-- Data for Name: preferences; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4479 (class 0 OID 193257)
-- Dependencies: 289
-- Data for Name: preferences_sparql; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4480 (class 0 OID 193263)
-- Dependencies: 290
-- Data for Name: preferred_term; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4481 (class 0 OID 193268)
-- Dependencies: 291
-- Data for Name: project_description; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4483 (class 0 OID 193274)
-- Dependencies: 293
-- Data for Name: proposition; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4484 (class 0 OID 193281)
-- Dependencies: 294
-- Data for Name: proposition_modification; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4485 (class 0 OID 193286)
-- Dependencies: 295
-- Data for Name: proposition_modification_detail; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4488 (class 0 OID 193293)
-- Dependencies: 298
-- Data for Name: relation_group; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4489 (class 0 OID 193298)
-- Dependencies: 299
-- Data for Name: releases; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4491 (class 0 OID 193304)
-- Dependencies: 301
-- Data for Name: roles; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.roles VALUES (1, 'superAdmin', 'Super Administrateur pour tout gérer tout thésaurus et tout utilisateur');
INSERT INTO public.roles VALUES (2, 'admin', 'administrateur pour un domaine ou parc de thésaurus');
INSERT INTO public.roles VALUES (3, 'manager', 'gestionnaire de thésaurus, pas de création de thésaurus');
INSERT INTO public.roles VALUES (4, 'contributor', 'traducteur, notes, candidats, images');


--
-- TOC entry 4493 (class 0 OID 193310)
-- Dependencies: 303
-- Data for Name: routine_mail; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4494 (class 0 OID 193316)
-- Dependencies: 304
-- Data for Name: split_non_preferred_term; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4495 (class 0 OID 193319)
-- Dependencies: 305
-- Data for Name: status; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.status VALUES (1, 'En attente');
INSERT INTO public.status VALUES (2, 'Inséré');
INSERT INTO public.status VALUES (3, 'Rejeté');


--
-- TOC entry 4499 (class 0 OID 193327)
-- Dependencies: 309
-- Data for Name: term; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4501 (class 0 OID 193337)
-- Dependencies: 311
-- Data for Name: term_candidat; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4503 (class 0 OID 193346)
-- Dependencies: 313
-- Data for Name: term_historique; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4505 (class 0 OID 193355)
-- Dependencies: 315
-- Data for Name: thesaurus; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4506 (class 0 OID 193364)
-- Dependencies: 316
-- Data for Name: thesaurus_alignement_source; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4507 (class 0 OID 193369)
-- Dependencies: 317
-- Data for Name: thesaurus_array; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4508 (class 0 OID 193376)
-- Dependencies: 318
-- Data for Name: thesaurus_dcterms; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4510 (class 0 OID 193382)
-- Dependencies: 320
-- Data for Name: thesaurus_label; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4511 (class 0 OID 193389)
-- Dependencies: 321
-- Data for Name: thesohomepage; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4514 (class 0 OID 193396)
-- Dependencies: 324
-- Data for Name: user_group_label; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4515 (class 0 OID 193402)
-- Dependencies: 325
-- Data for Name: user_group_thesaurus; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4516 (class 0 OID 193407)
-- Dependencies: 326
-- Data for Name: user_role_group; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4517 (class 0 OID 193410)
-- Dependencies: 327
-- Data for Name: user_role_only_on; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4518 (class 0 OID 193415)
-- Dependencies: 328
-- Data for Name: users; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.users VALUES (-1, '', 'f904c777b699793b01dsqe041f87dsq158d94cd', false, 'anonyme@anonyme.fr', false, false, false, NULL, false, NULL, false, NULL);
INSERT INTO public.users VALUES (1, 'admin', '21232f297a57a5a743894a0e4a801fc3', true, 'admin@domaine1.fr', false, false, true, NULL, false, NULL, false, NULL);


--
-- TOC entry 4519 (class 0 OID 193427)
-- Dependencies: 329
-- Data for Name: users_historique; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4520 (class 0 OID 193434)
-- Dependencies: 330
-- Data for Name: version_history; Type: TABLE DATA; Schema: public; Owner: -
--



--
-- TOC entry 4535 (class 0 OID 0)
-- Dependencies: 219
-- Name: alignement_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.alignement_id_seq', 1, true);


--
-- TOC entry 4536 (class 0 OID 0)
-- Dependencies: 221
-- Name: alignement_preferences_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.alignement_preferences_id_seq', 1, false);


--
-- TOC entry 4537 (class 0 OID 0)
-- Dependencies: 223
-- Name: alignement_source__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.alignement_source__id_seq', 205, true);


--
-- TOC entry 4538 (class 0 OID 0)
-- Dependencies: 227
-- Name: candidat_messages_id_message_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.candidat_messages_id_message_seq', 1, true);


--
-- TOC entry 4539 (class 0 OID 0)
-- Dependencies: 231
-- Name: candidat_vote_id_vote_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.candidat_vote_id_vote_seq', 1, true);


--
-- TOC entry 4540 (class 0 OID 0)
-- Dependencies: 233
-- Name: concept__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.concept__id_seq', 1, true);


--
-- TOC entry 4541 (class 0 OID 0)
-- Dependencies: 235
-- Name: concept_candidat__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.concept_candidat__id_seq', 1, false);


--
-- TOC entry 4542 (class 0 OID 0)
-- Dependencies: 239
-- Name: concept_group__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.concept_group__id_seq', 1, true);


--
-- TOC entry 4543 (class 0 OID 0)
-- Dependencies: 242
-- Name: concept_group_historique__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.concept_group_historique__id_seq', 1, false);


--
-- TOC entry 4544 (class 0 OID 0)
-- Dependencies: 246
-- Name: concept_group_label_historique__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.concept_group_label_historique__id_seq', 1, true);


--
-- TOC entry 4545 (class 0 OID 0)
-- Dependencies: 244
-- Name: concept_group_label_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.concept_group_label_id_seq', 1, true);


--
-- TOC entry 4546 (class 0 OID 0)
-- Dependencies: 249
-- Name: concept_historique__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.concept_historique__id_seq', 1, true);


--
-- TOC entry 4547 (class 0 OID 0)
-- Dependencies: 331
-- Name: concept_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.concept_id_seq', 1, false);


--
-- TOC entry 4548 (class 0 OID 0)
-- Dependencies: 259
-- Name: external_images_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.external_images_id_seq', 1, true);


--
-- TOC entry 4549 (class 0 OID 0)
-- Dependencies: 261
-- Name: facet_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.facet_id_seq', 1, false);


--
-- TOC entry 4550 (class 0 OID 0)
-- Dependencies: 263
-- Name: gps_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.gps_id_seq', 1, true);


--
-- TOC entry 4551 (class 0 OID 0)
-- Dependencies: 264
-- Name: gps_preferences_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.gps_preferences_id_seq', 1, false);


--
-- TOC entry 4552 (class 0 OID 0)
-- Dependencies: 267
-- Name: graph_view_exported_concept_branch_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.graph_view_exported_concept_branch_id_seq', 1, true);


--
-- TOC entry 4553 (class 0 OID 0)
-- Dependencies: 268
-- Name: graph_view_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.graph_view_id_seq', 1, true);


--
-- TOC entry 4554 (class 0 OID 0)
-- Dependencies: 273
-- Name: languages_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.languages_id_seq', 193, true);


--
-- TOC entry 4555 (class 0 OID 0)
-- Dependencies: 279
-- Name: non_preferred_term_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.non_preferred_term_id_seq', 1, true);


--
-- TOC entry 4556 (class 0 OID 0)
-- Dependencies: 280
-- Name: note__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.note__id_seq', 1, true);


--
-- TOC entry 4557 (class 0 OID 0)
-- Dependencies: 282
-- Name: note_historique__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.note_historique__id_seq', 1, true);


--
-- TOC entry 4558 (class 0 OID 0)
-- Dependencies: 332
-- Name: password_reset_token_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.password_reset_token_id_seq', 1, false);


--
-- TOC entry 4559 (class 0 OID 0)
-- Dependencies: 287
-- Name: pref__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.pref__id_seq', 1, true);


--
-- TOC entry 4560 (class 0 OID 0)
-- Dependencies: 292
-- Name: project_description_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.project_description_id_seq', 1, true);


--
-- TOC entry 4561 (class 0 OID 0)
-- Dependencies: 296
-- Name: proposition_modification_detail_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.proposition_modification_detail_id_seq', 1, true);


--
-- TOC entry 4562 (class 0 OID 0)
-- Dependencies: 297
-- Name: proposition_modification_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.proposition_modification_id_seq', 1, true);


--
-- TOC entry 4563 (class 0 OID 0)
-- Dependencies: 300
-- Name: releases_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.releases_id_seq', 1, true);


--
-- TOC entry 4564 (class 0 OID 0)
-- Dependencies: 302
-- Name: role_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.role_id_seq', 6, true);


--
-- TOC entry 4565 (class 0 OID 0)
-- Dependencies: 306
-- Name: status_id_status_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.status_id_status_seq', 1, false);


--
-- TOC entry 4566 (class 0 OID 0)
-- Dependencies: 307
-- Name: status_id_status_seq1; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.status_id_status_seq1', 1, false);


--
-- TOC entry 4567 (class 0 OID 0)
-- Dependencies: 308
-- Name: term__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.term__id_seq', 1, true);


--
-- TOC entry 4568 (class 0 OID 0)
-- Dependencies: 310
-- Name: term_candidat__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.term_candidat__id_seq', 1, false);


--
-- TOC entry 4569 (class 0 OID 0)
-- Dependencies: 312
-- Name: term_historique__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.term_historique__id_seq', 1, true);


--
-- TOC entry 4570 (class 0 OID 0)
-- Dependencies: 275
-- Name: thesaurus_array_facet_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.thesaurus_array_facet_id_seq', 1, true);


--
-- TOC entry 4571 (class 0 OID 0)
-- Dependencies: 319
-- Name: thesaurus_dcterms_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.thesaurus_dcterms_id_seq', 1, true);


--
-- TOC entry 4572 (class 0 OID 0)
-- Dependencies: 314
-- Name: thesaurus_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.thesaurus_id_seq', 1, true);


--
-- TOC entry 4573 (class 0 OID 0)
-- Dependencies: 322
-- Name: user__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.user__id_seq', 2, true);


--
-- TOC entry 4574 (class 0 OID 0)
-- Dependencies: 323
-- Name: user_group_label__id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.user_group_label__id_seq', 1, true);


--
-- TOC entry 4258 (class 2606 OID 193443)
-- Name: version_history VersionHistory_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.version_history
    ADD CONSTRAINT "VersionHistory_pkey" PRIMARY KEY ("idVersionhistory");


--
-- TOC entry 4053 (class 2606 OID 193445)
-- Name: alignement alignement_internal_id_concept_internal_id_thesaurus_uri_ta_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.alignement
    ADD CONSTRAINT alignement_internal_id_concept_internal_id_thesaurus_uri_ta_key UNIQUE (internal_id_concept, internal_id_thesaurus, uri_target);


--
-- TOC entry 4055 (class 2606 OID 193447)
-- Name: alignement alignement_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.alignement
    ADD CONSTRAINT alignement_pkey PRIMARY KEY (id);


--
-- TOC entry 4057 (class 2606 OID 193449)
-- Name: alignement_preferences alignement_preferences_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.alignement_preferences
    ADD CONSTRAINT alignement_preferences_pkey PRIMARY KEY (id_thesaurus, id_user, id_concept_depart, id_alignement_source);


--
-- TOC entry 4059 (class 2606 OID 193451)
-- Name: alignement_source alignement_source_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.alignement_source
    ADD CONSTRAINT alignement_source_pkey PRIMARY KEY (id);


--
-- TOC entry 4061 (class 2606 OID 193453)
-- Name: alignement_source alignement_source_source_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.alignement_source
    ADD CONSTRAINT alignement_source_source_key UNIQUE (source);


--
-- TOC entry 4063 (class 2606 OID 193455)
-- Name: alignement_type alignment_type_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.alignement_type
    ADD CONSTRAINT alignment_type_pkey PRIMARY KEY (id);


--
-- TOC entry 4065 (class 2606 OID 193457)
-- Name: bt_type bt_type_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bt_type
    ADD CONSTRAINT bt_type_pkey PRIMARY KEY (id);


--
-- TOC entry 4067 (class 2606 OID 193459)
-- Name: bt_type bt_type_relation_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bt_type
    ADD CONSTRAINT bt_type_relation_key UNIQUE (relation);


--
-- TOC entry 4069 (class 2606 OID 193461)
-- Name: candidat_messages candidat_messages_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.candidat_messages
    ADD CONSTRAINT candidat_messages_pkey PRIMARY KEY (id_message);


--
-- TOC entry 4071 (class 2606 OID 193463)
-- Name: candidat_status candidat_status_id_concept_id_thesaurus_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.candidat_status
    ADD CONSTRAINT candidat_status_id_concept_id_thesaurus_key UNIQUE (id_concept, id_thesaurus);


--
-- TOC entry 4073 (class 2606 OID 193465)
-- Name: candidat_vote candidat_vote_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.candidat_vote
    ADD CONSTRAINT candidat_vote_pkey PRIMARY KEY (id_vote);


--
-- TOC entry 4075 (class 2606 OID 193467)
-- Name: compound_equivalence compound_equivalence_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.compound_equivalence
    ADD CONSTRAINT compound_equivalence_pkey PRIMARY KEY (id_split_nonpreferredterm, id_preferredterm);


--
-- TOC entry 4082 (class 2606 OID 193469)
-- Name: concept_candidat concept_candidat_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_candidat
    ADD CONSTRAINT concept_candidat_id_key UNIQUE (id);


--
-- TOC entry 4084 (class 2606 OID 193471)
-- Name: concept_candidat concept_candidat_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_candidat
    ADD CONSTRAINT concept_candidat_pkey PRIMARY KEY (id_concept, id_thesaurus);


--
-- TOC entry 4109 (class 2606 OID 193473)
-- Name: concept_historique concept_copy_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_historique
    ADD CONSTRAINT concept_copy_pkey PRIMARY KEY (id_concept, id_thesaurus, id_group, id_user, modified);


--
-- TOC entry 4086 (class 2606 OID 193644)
-- Name: concept_dcterms concept_dcterms_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_dcterms
    ADD CONSTRAINT concept_dcterms_pkey PRIMARY KEY (id_concept, id_thesaurus, name, value);


--
-- TOC entry 4088 (class 2606 OID 193477)
-- Name: concept_facet concept_facettes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_facet
    ADD CONSTRAINT concept_facettes_pkey PRIMARY KEY (id_facet, id_thesaurus, id_concept);


--
-- TOC entry 4111 (class 2606 OID 193479)
-- Name: concept_replacedby concept_fusion_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_replacedby
    ADD CONSTRAINT concept_fusion_pkey PRIMARY KEY (id_concept1, id_concept2, id_thesaurus);


--
-- TOC entry 4094 (class 2606 OID 193481)
-- Name: concept_group_concept concept_group_concept_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_group_concept
    ADD CONSTRAINT concept_group_concept_pkey PRIMARY KEY (idgroup, idthesaurus, idconcept);


--
-- TOC entry 4098 (class 2606 OID 193483)
-- Name: concept_group_historique concept_group_copy_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_group_historique
    ADD CONSTRAINT concept_group_copy_pkey PRIMARY KEY (idgroup, idthesaurus, modified, id_user);


--
-- TOC entry 4105 (class 2606 OID 193485)
-- Name: concept_group_label_historique concept_group_label_copy_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_group_label_historique
    ADD CONSTRAINT concept_group_label_copy_pkey PRIMARY KEY (lang, idthesaurus, lexicalvalue, modified, id_user);


--
-- TOC entry 4100 (class 2606 OID 193487)
-- Name: concept_group_label concept_group_label_idgrouplabel_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_group_label
    ADD CONSTRAINT concept_group_label_idgrouplabel_key UNIQUE (id);


--
-- TOC entry 4103 (class 2606 OID 193489)
-- Name: concept_group_label concept_group_label_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_group_label
    ADD CONSTRAINT concept_group_label_pkey PRIMARY KEY (id);


--
-- TOC entry 4092 (class 2606 OID 193491)
-- Name: concept_group concept_group_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_group
    ADD CONSTRAINT concept_group_pkey PRIMARY KEY (idgroup, idthesaurus);


--
-- TOC entry 4107 (class 2606 OID 193493)
-- Name: concept_group_type concept_group_type_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_group_type
    ADD CONSTRAINT concept_group_type_pkey PRIMARY KEY (code, label);


--
-- TOC entry 4079 (class 2606 OID 193495)
-- Name: concept concept_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept
    ADD CONSTRAINT concept_pkey PRIMARY KEY (id_concept, id_thesaurus);


--
-- TOC entry 4113 (class 2606 OID 193497)
-- Name: concept_term_candidat concept_term_candidat_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_term_candidat
    ADD CONSTRAINT concept_term_candidat_pkey PRIMARY KEY (id_concept, id_term, id_thesaurus);


--
-- TOC entry 4115 (class 2606 OID 193640)
-- Name: concept_type concept_type_theso; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concept_type
    ADD CONSTRAINT concept_type_theso PRIMARY KEY (code, id_theso);


--
-- TOC entry 4117 (class 2606 OID 193501)
-- Name: copyright copyright_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.copyright
    ADD CONSTRAINT copyright_pkey PRIMARY KEY (id_thesaurus);


--
-- TOC entry 4119 (class 2606 OID 193503)
-- Name: corpus_link corpus_link_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.corpus_link
    ADD CONSTRAINT corpus_link_pkey PRIMARY KEY (id_theso, corpus_name);


--
-- TOC entry 4121 (class 2606 OID 193505)
-- Name: custom_concept_attribute custom_concept_attribute_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_concept_attribute
    ADD CONSTRAINT custom_concept_attribute_pkey PRIMARY KEY ("idConcept");


--
-- TOC entry 4123 (class 2606 OID 193507)
-- Name: custom_term_attribute custom_term_attribute_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.custom_term_attribute
    ADD CONSTRAINT custom_term_attribute_pkey PRIMARY KEY (identifier);




--
-- TOC entry 4125 (class 2606 OID 193509)
-- Name: external_images external_images_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.external_images
    ADD CONSTRAINT external_images_pkey PRIMARY KEY (id);


--
-- TOC entry 4127 (class 2606 OID 193511)
-- Name: external_images external_images_unique; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.external_images
    ADD CONSTRAINT external_images_unique UNIQUE (id_concept, id_thesaurus, external_uri);


--
-- TOC entry 4129 (class 2606 OID 193513)
-- Name: external_resources external_resources_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.external_resources
    ADD CONSTRAINT external_resources_pkey PRIMARY KEY (id_concept, id_thesaurus, external_uri);


--
-- TOC entry 4131 (class 2606 OID 193515)
-- Name: gps gps_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.gps
    ADD CONSTRAINT gps_pkey PRIMARY KEY (id);


--
-- TOC entry 4135 (class 2606 OID 193517)
-- Name: graph_view_exported_concept_branch graph_view_exported_concept_branch_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.graph_view_exported_concept_branch
    ADD CONSTRAINT graph_view_exported_concept_branch_pkey PRIMARY KEY (id);


--
-- TOC entry 4133 (class 2606 OID 193519)
-- Name: graph_view graph_view_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.graph_view
    ADD CONSTRAINT graph_view_pkey PRIMARY KEY (id);


--
-- TOC entry 4140 (class 2606 OID 193521)
-- Name: hierarchical_relationship_historique hierarchical_relationship_copy_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hierarchical_relationship_historique
    ADD CONSTRAINT hierarchical_relationship_copy_pkey PRIMARY KEY (id_concept1, id_thesaurus, role, id_concept2, modified, id_user);


--
-- TOC entry 4137 (class 2606 OID 193523)
-- Name: hierarchical_relationship hierarchical_relationship_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hierarchical_relationship
    ADD CONSTRAINT hierarchical_relationship_pkey PRIMARY KEY (id_concept1, id_thesaurus, role, id_concept2);


--
-- TOC entry 4142 (class 2606 OID 193525)
-- Name: homepage homepage_lang_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.homepage
    ADD CONSTRAINT homepage_lang_key UNIQUE (lang);


--
-- TOC entry 4144 (class 2606 OID 193527)
-- Name: languages_iso639 languages_iso639_iso639_1_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.languages_iso639
    ADD CONSTRAINT languages_iso639_iso639_1_key UNIQUE (iso639_1);


--
-- TOC entry 4146 (class 2606 OID 193529)
-- Name: languages_iso639 languages_iso639_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.languages_iso639
    ADD CONSTRAINT languages_iso639_pkey PRIMARY KEY (id);


--
-- TOC entry 4150 (class 2606 OID 193531)
-- Name: non_preferred_term non_prefered_term_unique; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.non_preferred_term
    ADD CONSTRAINT non_prefered_term_unique UNIQUE (id_term, lexical_value, lang, id_thesaurus);


--
-- TOC entry 4155 (class 2606 OID 193533)
-- Name: non_preferred_term_historique non_preferred_term_copy_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.non_preferred_term_historique
    ADD CONSTRAINT non_preferred_term_copy_pkey PRIMARY KEY (id_term, lexical_value, lang, id_thesaurus, modified, id_user);


--
-- TOC entry 4152 (class 2606 OID 193535)
-- Name: non_preferred_term non_preferred_term_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.non_preferred_term
    ADD CONSTRAINT non_preferred_term_pkey PRIMARY KEY (id);


--
-- TOC entry 4166 (class 2606 OID 193537)
-- Name: note_historique note_copy_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.note_historique
    ADD CONSTRAINT note_copy_pkey PRIMARY KEY (id, modified, id_user);


--
-- TOC entry 4164 (class 2606 OID 193539)
-- Name: note note_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.note
    ADD CONSTRAINT note_pkey PRIMARY KEY (id);


--
-- TOC entry 4170 (class 2606 OID 193541)
-- Name: nt_type nt_type_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.nt_type
    ADD CONSTRAINT nt_type_pkey PRIMARY KEY (id);


--
-- TOC entry 4172 (class 2606 OID 193543)
-- Name: nt_type nt_type_relation_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.nt_type
    ADD CONSTRAINT nt_type_relation_key UNIQUE (relation);


--
-- TOC entry 4260 (class 2606 OID 193769)
-- Name: password_reset_token password_reset_token_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_token
    ADD CONSTRAINT password_reset_token_pkey PRIMARY KEY (id);


--
-- TOC entry 4262 (class 2606 OID 193771)
-- Name: password_reset_token password_reset_token_token_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_token
    ADD CONSTRAINT password_reset_token_token_key UNIQUE (token);


--
-- TOC entry 4175 (class 2606 OID 193545)
-- Name: permuted permuted_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permuted
    ADD CONSTRAINT permuted_pkey PRIMARY KEY (ord, id_concept, id_group, id_thesaurus, id_lang, lexical_value, ispreferredterm);


--
-- TOC entry 4168 (class 2606 OID 193547)
-- Name: note_type pk_note_type; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.note_type
    ADD CONSTRAINT pk_note_type PRIMARY KEY (code);


--
-- TOC entry 4197 (class 2606 OID 193549)
-- Name: relation_group pk_relation_group; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.relation_group
    ADD CONSTRAINT pk_relation_group PRIMARY KEY (id_group1, id_thesaurus, relation, id_group2);


--
-- TOC entry 4177 (class 2606 OID 193551)
-- Name: preferences preferences_id_thesaurus_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.preferences
    ADD CONSTRAINT preferences_id_thesaurus_key UNIQUE (id_thesaurus);


--
-- TOC entry 4179 (class 2606 OID 193553)
-- Name: preferences preferences_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.preferences
    ADD CONSTRAINT preferences_pkey PRIMARY KEY (id_pref);


--
-- TOC entry 4181 (class 2606 OID 193555)
-- Name: preferences preferences_preferredname_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.preferences
    ADD CONSTRAINT preferences_preferredname_key UNIQUE (preferredname);


--
-- TOC entry 4183 (class 2606 OID 193557)
-- Name: preferences_sparql preferences_sparql_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.preferences_sparql
    ADD CONSTRAINT preferences_sparql_pkey PRIMARY KEY (thesaurus);


--
-- TOC entry 4187 (class 2606 OID 193559)
-- Name: preferred_term preferred_term_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.preferred_term
    ADD CONSTRAINT preferred_term_pkey PRIMARY KEY (id_concept, id_thesaurus);


--
-- TOC entry 4189 (class 2606 OID 193561)
-- Name: project_description project_description_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.project_description
    ADD CONSTRAINT project_description_pkey PRIMARY KEY (id);


--
-- TOC entry 4195 (class 2606 OID 193563)
-- Name: proposition_modification_detail proposition_modification_detail_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.proposition_modification_detail
    ADD CONSTRAINT proposition_modification_detail_pkey PRIMARY KEY (id);


--
-- TOC entry 4193 (class 2606 OID 193565)
-- Name: proposition_modification proposition_modification_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.proposition_modification
    ADD CONSTRAINT proposition_modification_pkey PRIMARY KEY (id);


--
-- TOC entry 4191 (class 2606 OID 193567)
-- Name: proposition proposition_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.proposition
    ADD CONSTRAINT proposition_pkey PRIMARY KEY (id_concept, id_user, id_thesaurus);


--
-- TOC entry 4199 (class 2606 OID 193569)
-- Name: releases releases_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.releases
    ADD CONSTRAINT releases_pkey PRIMARY KEY (id);


--
-- TOC entry 4201 (class 2606 OID 193571)
-- Name: roles role_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT role_pkey PRIMARY KEY (id);


--
-- TOC entry 4203 (class 2606 OID 193573)
-- Name: routine_mail routine_mail_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.routine_mail
    ADD CONSTRAINT routine_mail_pkey PRIMARY KEY (id_thesaurus);


--
-- TOC entry 4205 (class 2606 OID 193575)
-- Name: status status_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.status
    ADD CONSTRAINT status_pkey PRIMARY KEY (id_status);


--
-- TOC entry 4218 (class 2606 OID 193577)
-- Name: term_candidat term_candidat_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_candidat
    ADD CONSTRAINT term_candidat_pkey PRIMARY KEY (id_term, lexical_value, lang, id_thesaurus, contributor);


--
-- TOC entry 4221 (class 2606 OID 193579)
-- Name: term_historique term_copy_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_historique
    ADD CONSTRAINT term_copy_pkey PRIMARY KEY (id, modified, id_user);


--
-- TOC entry 4210 (class 2606 OID 193581)
-- Name: term term_id_term_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term
    ADD CONSTRAINT term_id_term_key UNIQUE (id_term, lang, id_thesaurus);


--
-- TOC entry 4212 (class 2606 OID 193583)
-- Name: term term_id_term_lexical_value_lang_id_thesaurus_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term
    ADD CONSTRAINT term_id_term_lexical_value_lang_id_thesaurus_key UNIQUE (id_term, lexical_value, lang, id_thesaurus);


--
-- TOC entry 4215 (class 2606 OID 193585)
-- Name: term term_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term
    ADD CONSTRAINT term_pkey PRIMARY KEY (id);


--
-- TOC entry 4225 (class 2606 OID 193587)
-- Name: thesaurus_alignement_source thesaurus_alignement_source_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.thesaurus_alignement_source
    ADD CONSTRAINT thesaurus_alignement_source_pkey PRIMARY KEY (id_thesaurus, id_alignement_source);


--
-- TOC entry 4228 (class 2606 OID 193589)
-- Name: thesaurus_array thesaurus_array_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.thesaurus_array
    ADD CONSTRAINT thesaurus_array_pkey PRIMARY KEY (id_facet, id_thesaurus, id_concept_parent);


--
-- TOC entry 4230 (class 2606 OID 193591)
-- Name: thesaurus_dcterms thesaurus_dcterms_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.thesaurus_dcterms
    ADD CONSTRAINT thesaurus_dcterms_pkey PRIMARY KEY (id);


--
-- TOC entry 4232 (class 2606 OID 193593)
-- Name: thesaurus_dcterms thesaurus_dcterms_uniquekey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.thesaurus_dcterms
    ADD CONSTRAINT thesaurus_dcterms_uniquekey UNIQUE (id_thesaurus, name, value);


--
-- TOC entry 4234 (class 2606 OID 193595)
-- Name: thesaurus_label thesaurus_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.thesaurus_label
    ADD CONSTRAINT thesaurus_pkey PRIMARY KEY (id_thesaurus, lang, title);


--
-- TOC entry 4223 (class 2606 OID 193597)
-- Name: thesaurus thesaurus_pkey1; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.thesaurus
    ADD CONSTRAINT thesaurus_pkey1 PRIMARY KEY (id_thesaurus, id_ark);


--
-- TOC entry 4238 (class 2606 OID 193599)
-- Name: thesohomepage thesohomepage_idtheso_lang_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.thesohomepage
    ADD CONSTRAINT thesohomepage_idtheso_lang_key UNIQUE (idtheso, lang);


--
-- TOC entry 4236 (class 2606 OID 193601)
-- Name: thesaurus_label unique_thesau_lang; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.thesaurus_label
    ADD CONSTRAINT unique_thesau_lang UNIQUE (id_thesaurus, lang);


--
-- TOC entry 4240 (class 2606 OID 193603)
-- Name: user_group_label user_group-label_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_group_label
    ADD CONSTRAINT "user_group-label_pkey" PRIMARY KEY (id_group);


--
-- TOC entry 4246 (class 2606 OID 193605)
-- Name: user_role_group user_group_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_group
    ADD CONSTRAINT user_group_pkey UNIQUE (id_user, id_group);


--
-- TOC entry 4242 (class 2606 OID 193607)
-- Name: user_group_thesaurus user_group_thesaurus_id_thesaurus_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_group_thesaurus
    ADD CONSTRAINT user_group_thesaurus_id_thesaurus_key UNIQUE (id_thesaurus);


--
-- TOC entry 4244 (class 2606 OID 193609)
-- Name: user_group_thesaurus user_group_thesaurus_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_group_thesaurus
    ADD CONSTRAINT user_group_thesaurus_pkey PRIMARY KEY (id_group, id_thesaurus);


--
-- TOC entry 4250 (class 2606 OID 193611)
-- Name: users user_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT user_pkey PRIMARY KEY (id_user);


--
-- TOC entry 4248 (class 2606 OID 193613)
-- Name: user_role_only_on user_role_only_on_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role_only_on
    ADD CONSTRAINT user_role_only_on_pkey PRIMARY KEY (id_user, id_role, id_theso);


--
-- TOC entry 4256 (class 2606 OID 193615)
-- Name: users_historique users_historique_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users_historique
    ADD CONSTRAINT users_historique_pkey PRIMARY KEY (id_user);


--
-- TOC entry 4252 (class 2606 OID 193617)
-- Name: users users_mail_key1; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_mail_key1 UNIQUE (mail);


--
-- TOC entry 4254 (class 2606 OID 193619)
-- Name: users users_username_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_username_key UNIQUE (username);


--
-- TOC entry 4090 (class 1259 OID 193620)
-- Name: concept_group_id_ark_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX concept_group_id_ark_idx ON public.concept_group USING btree (id_ark);


--
-- TOC entry 4101 (class 1259 OID 193621)
-- Name: concept_group_label_lexicalvalue_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX concept_group_label_lexicalvalue_idx ON public.concept_group_label USING btree (lexicalvalue);


--
-- TOC entry 4076 (class 1259 OID 193622)
-- Name: concept_id_ark_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX concept_id_ark_idx ON public.concept USING btree (id_ark);


--
-- TOC entry 4077 (class 1259 OID 193623)
-- Name: concept_notation_unaccent; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX concept_notation_unaccent ON public.concept USING gin (public.f_unaccent(lower((notation)::text)) public.gin_trgm_ops);


--
-- TOC entry 4095 (class 1259 OID 193726)
-- Name: idx_cgc_idconcept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cgc_idconcept ON public.concept_group_concept USING btree (idconcept);


--
-- TOC entry 4096 (class 1259 OID 193720)
-- Name: idx_cgc_thesaurus_concept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cgc_thesaurus_concept ON public.concept_group_concept USING btree (idthesaurus, idconcept);


--
-- TOC entry 4080 (class 1259 OID 193727)
-- Name: idx_concept_active; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_concept_active ON public.concept USING btree (id_concept, id_thesaurus) WHERE ((status)::text <> 'CA'::text);


--
-- TOC entry 4089 (class 1259 OID 193725)
-- Name: idx_concept_facet_facet_thesaurus; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_concept_facet_facet_thesaurus ON public.concept_facet USING btree (id_facet, id_thesaurus);


--
-- TOC entry 4138 (class 1259 OID 193721)
-- Name: idx_hr_concept2_thesaurus_role; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_hr_concept2_thesaurus_role ON public.hierarchical_relationship USING btree (id_concept2, id_thesaurus, role);


--
-- TOC entry 4147 (class 1259 OID 193755)
-- Name: idx_non_preferred_term_lexical_value_norm_trgm; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_non_preferred_term_lexical_value_norm_trgm ON public.non_preferred_term USING gin (lexical_value_norm public.gin_trgm_ops);


--
-- TOC entry 4184 (class 1259 OID 193722)
-- Name: idx_pt_concept_thesaurus_term; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pt_concept_thesaurus_term ON public.preferred_term USING btree (id_concept, id_thesaurus, id_term);


--
-- TOC entry 4206 (class 1259 OID 193723)
-- Name: idx_term_lang_id_lexval; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_term_lang_id_lexval ON public.term USING btree (lang, id_term, lexical_value);


--
-- TOC entry 4207 (class 1259 OID 193744)
-- Name: idx_term_lexical_value_norm_trgm; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_term_lexical_value_norm_trgm ON public.term USING gin (lexical_value_norm public.gin_trgm_ops);


--
-- TOC entry 4226 (class 1259 OID 193724)
-- Name: idx_thesaurus_array_thesaurus_parent; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_thesaurus_array_thesaurus_parent ON public.thesaurus_array USING btree (id_thesaurus, id_concept_parent);


--
-- TOC entry 4208 (class 1259 OID 193624)
-- Name: index_lexical_value; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX index_lexical_value ON public.term USING btree (lexical_value);


--
-- TOC entry 4219 (class 1259 OID 193625)
-- Name: index_lexical_value_copy; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX index_lexical_value_copy ON public.term_historique USING btree (lexical_value);


--
-- TOC entry 4148 (class 1259 OID 193626)
-- Name: index_lexical_value_npt; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX index_lexical_value_npt ON public.non_preferred_term USING btree (lexical_value);


--
-- TOC entry 4156 (class 1259 OID 193627)
-- Name: note_id_concept_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX note_id_concept_idx ON public.note USING btree (id_concept) WITH (deduplicate_items='true');


--
-- TOC entry 4157 (class 1259 OID 193628)
-- Name: note_id_term_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX note_id_term_idx ON public.note USING btree (id_term) WITH (deduplicate_items='true');


--
-- TOC entry 4158 (class 1259 OID 193629)
-- Name: note_id_thesaurus_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX note_id_thesaurus_idx ON public.note USING btree (id_thesaurus) WITH (deduplicate_items='true');


--
-- TOC entry 4159 (class 1259 OID 193630)
-- Name: note_identifier_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX note_identifier_idx ON public.note USING btree (identifier);


--
-- TOC entry 4160 (class 1259 OID 193631)
-- Name: note_lang_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX note_lang_idx ON public.note USING btree (lang) WITH (deduplicate_items='true');


--
-- TOC entry 4161 (class 1259 OID 193632)
-- Name: note_lexical_value_unaccent; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX note_lexical_value_unaccent ON public.note USING gin (public.f_unaccent(lower((lexicalvalue)::text)) public.gin_trgm_ops);


--
-- TOC entry 4162 (class 1259 OID 193633)
-- Name: note_notetypecode_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX note_notetypecode_idx ON public.note USING btree (notetypecode bpchar_pattern_ops) WITH (deduplicate_items='true');


--
-- TOC entry 4173 (class 1259 OID 193634)
-- Name: permuted_lexical_value_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX permuted_lexical_value_idx ON public.permuted USING btree (lexical_value);


--
-- TOC entry 4185 (class 1259 OID 193635)
-- Name: preferred_term_id_term_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX preferred_term_id_term_idx ON public.preferred_term USING btree (id_term);


--
-- TOC entry 4153 (class 1259 OID 193636)
-- Name: term_lexical_value_npt_unaccent; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX term_lexical_value_npt_unaccent ON public.non_preferred_term USING gin (public.f_unaccent(lower((lexical_value)::text)) public.gin_trgm_ops);


--
-- TOC entry 4213 (class 1259 OID 193637)
-- Name: term_lexical_value_unaccent; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX term_lexical_value_unaccent ON public.term USING gin (public.f_unaccent(lower((lexical_value)::text)) public.gin_trgm_ops);


--
-- TOC entry 4216 (class 1259 OID 193638)
-- Name: terms_values_gin; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX terms_values_gin ON public.term USING gin (lexical_value public.gin_trgm_ops);


--
-- TOC entry 4263 (class 2606 OID 193772)
-- Name: password_reset_token password_reset_token_id_user_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_token
    ADD CONSTRAINT password_reset_token_id_user_fkey FOREIGN KEY (id_user) REFERENCES public.users(id_user);


-- Completed on 2026-02-11 15:29:08 CET

--
-- PostgreSQL database dump complete
--







