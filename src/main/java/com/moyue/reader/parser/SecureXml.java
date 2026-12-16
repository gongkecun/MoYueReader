package com.moyue.reader.parser;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

/** Hardened DOM helpers: external entities and external DTD loading are disabled. */
final class SecureXml {
    private SecureXml() {
    }

    static Document parse(InputStream in) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setExpandEntityReferences(false);
        factory.setXIncludeAware(false);
        setFeature(factory, XMLConstants.FEATURE_SECURE_PROCESSING, true);
        setFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
        setFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
        setFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
        return builder.parse(in);
    }

    private static void setFeature(DocumentBuilderFactory factory, String feature, boolean value) {
        try {
            factory.setFeature(feature, value);
        } catch (Exception ignored) {
            // Parser implementations differ; secure processing is still requested above.
        }
    }

    static String localName(Node node) {
        String local = node.getLocalName();
        if (local != null && !local.isEmpty()) {
            return local;
        }
        String name = node.getNodeName();
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    static String attr(Element el, String name) {
        String value = el.getAttribute(name);
        if (value != null && !value.isEmpty()) {
            return value;
        }
        return "";
    }

    static List<Element> descendants(Element root, String localName) {
        List<Element> result = new ArrayList<Element>();
        if (root == null) {
            return result;
        }
        NodeList all = root.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Node node = all.item(i);
            if (node instanceof Element && localName.equals(localName(node))) {
                result.add((Element) node);
            }
        }
        return result;
    }

    static Element firstDescendant(Element root, String localName) {
        List<Element> list = descendants(root, localName);
        return list.isEmpty() ? null : list.get(0);
    }

    static List<Element> directChildren(Element parent, String localName) {
        List<Element> result = new ArrayList<Element>();
        if (parent == null) {
            return result;
        }
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && (localName == null || localName.equals(localName(n)))) {
                result.add((Element) n);
            }
        }
        return result;
    }

    static String text(Element el) {
        return el == null ? "" : ParserSupport.stripSpace(el.getTextContent());
    }
}
