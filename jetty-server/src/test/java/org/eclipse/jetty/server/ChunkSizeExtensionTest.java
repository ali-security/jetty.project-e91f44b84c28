//
// ========================================================================
// Copyright (c) 1995 Mort Bay Consulting Pty Ltd and others.
//
// This program and the accompanying materials are made available under the
// terms of the Eclipse Public License v. 2.0 which is available at
// https://www.eclipse.org/legal/epl-2.0, or the Apache License, Version 2.0
// which is available at https://www.apache.org/licenses/LICENSE-2.0.
//
// SPDX-License-Identifier: EPL-2.0 OR Apache-2.0
// ========================================================================
//

package org.eclipse.jetty.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.eclipse.jetty.http.HttpStatus;
import org.eclipse.jetty.http.HttpTester;
import org.eclipse.jetty.server.handler.AbstractHandler;
import org.eclipse.jetty.util.IO;
import org.eclipse.jetty.util.component.LifeCycle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;

public class ChunkSizeExtensionTest
{
    private Server _server;
    private LocalConnector _connector;
    private final List<String> _handled = new CopyOnWriteArrayList<>();

    /**
     * Reads the whole request content and echoes it back,
     * or responds with a 400 if the request content cannot be read.
     */
    private class ContentHandler extends AbstractHandler
    {
        @Override
        public void handle(String target, Request baseRequest, HttpServletRequest request, HttpServletResponse response) throws IOException
        {
            baseRequest.setHandled(true);
            _handled.add(request.getRequestURI());
            String content;
            try
            {
                content = IO.toString(request.getInputStream(), StandardCharsets.ISO_8859_1);
            }
            catch (IOException x)
            {
                response.setStatus(HttpStatus.BAD_REQUEST_400);
                response.setContentType("text/plain");
                response.getWriter().print(x);
                return;
            }
            response.setStatus(HttpStatus.OK_200);
            response.setContentType("text/plain");
            response.getWriter().print(content);
        }
    }

    @BeforeEach
    public void start() throws Exception
    {
        _server = new Server();
        _connector = new LocalConnector(_server);
        _server.addConnector(_connector);
        _server.setHandler(new ContentHandler());
        _server.start();
    }

    @AfterEach
    public void dispose()
    {
        LifeCycle.stop(_server);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testExtensionNoValue(boolean bws) throws Exception
    {
        String request = ("POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "10$W;$Wext\r\n" +
            "0123456789ABCDEF\r\n" +
            "0\r\n" +
            "\r\n").replace("$W", bws ? "\t" : "");
        HttpTester.Response response = HttpTester.parseResponse(_connector.getResponse(request));

        assertThat(response.getStatus(), equalTo(HttpStatus.OK_200));
        assertThat(response.getContent(), equalTo("0123456789ABCDEF"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testExtensionWithValue(boolean bws) throws Exception
    {
        String request = ("POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "1$W;$Wext$W=$Wval\r\n" +
            "X\r\n" +
            "0\r\n" +
            "\r\n").replace("$W", bws ? "\t" : "");
        HttpTester.Response response = HttpTester.parseResponse(_connector.getResponse(request));

        assertThat(response.getStatus(), equalTo(HttpStatus.OK_200));
        assertThat(response.getContent(), equalTo("X"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testExtensionWithQuotedValue(boolean bws) throws Exception
    {
        String request = ("POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "1$W;$Wext$W=$W\"val\"\r\n" +
            "X\r\n" +
            "0\r\n" +
            "\r\n").replace("$W", bws ? "\t" : "");
        HttpTester.Response response = HttpTester.parseResponse(_connector.getResponse(request));

        assertThat(response.getStatus(), equalTo(HttpStatus.OK_200));
        assertThat(response.getContent(), equalTo("X"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testMultipleExtensionsNoValues(boolean bws) throws Exception
    {
        String request = ("POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "4$W;$Wext1$W;$Wext2\r\n" +
            "0123\r\n" +
            "0\r\n" +
            "\r\n").replace("$W", bws ? "\t" : "");
        HttpTester.Response response = HttpTester.parseResponse(_connector.getResponse(request));

        assertThat(response.getStatus(), equalTo(HttpStatus.OK_200));
        assertThat(response.getContent(), equalTo("0123"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testMultipleExtensionsWithValues(boolean bws) throws Exception
    {
        String request = ("POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "4$W;$Wext1$W=$W1$W;$Wext2$W=$W2\r\n" +
            "0123\r\n" +
            "0\r\n" +
            "\r\n").replace("$W", bws ? "\t" : "");
        HttpTester.Response response = HttpTester.parseResponse(_connector.getResponse(request));

        assertThat(response.getStatus(), equalTo(HttpStatus.OK_200));
        assertThat(response.getContent(), equalTo("0123"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testMultipleExtensionsWithQuotes(boolean bws) throws Exception
    {
        String request = ("POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "4$W;$Wext1$W=$W\"1\"$W;$Wext2$W=$W\"2\"\r\n" +
            "0123\r\n" +
            "0\r\n" +
            "\r\n").replace("$W", bws ? "\t" : "");
        HttpTester.Response response = HttpTester.parseResponse(_connector.getResponse(request));

        assertThat(response.getStatus(), equalTo(HttpStatus.OK_200));
        assertThat(response.getContent(), equalTo("0123"));
    }

    @Test
    public void testEmptyExtension() throws Exception
    {
        // Cannot legally have an empty extension block after the ';' character.
        String request = "POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "a;\r\n" +
            "0123456789\r\n" +
            "0\r\n" +
            "\r\n";
        HttpTester.Response response = HttpTester.parseResponse(_connector.getResponse(request));

        assertThat(response.getStatus(), equalTo(HttpStatus.BAD_REQUEST_400));
        assertThat(response.getContent(), containsString("Early EOF"));
    }

    @Test
    public void testQuotesWithinQuotes() throws Exception
    {
        String request = "POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "1;a=\"\\\"val\\\"\"\r\n" +
            "X\r\n" +
            "0\r\n" +
            "\r\n";
        HttpTester.Response response = HttpTester.parseResponse(_connector.getResponse(request));

        assertThat(response.getStatus(), equalTo(HttpStatus.OK_200));
        assertThat(response.getContent(), equalTo("X"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testTerminalChunkWithExtension(boolean quoted) throws Exception
    {
        String request = ("POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "a\r\n" +
            "0123456789\r\n" +
            "0;ext=$Q1$Q\r\n" +
            "\r\n").replace("$Q", quoted ? "\"" : "");
        HttpTester.Response response = HttpTester.parseResponse(_connector.getResponse(request));

        assertThat(response.getStatus(), equalTo(HttpStatus.OK_200));
        assertThat(response.getContent(), equalTo("0123456789"));
    }

    @Test
    public void testTerminalChunkWithExtensionNoValue() throws Exception
    {
        String request = "POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "a\r\n" +
            "0123456789\r\n" +
            "0;ext\r\n" +
            "\r\n";
        HttpTester.Response response = HttpTester.parseResponse(_connector.getResponse(request));

        assertThat(response.getStatus(), equalTo(HttpStatus.OK_200));
        assertThat(response.getContent(), equalTo("0123456789"));
    }

    @Test
    public void testTerminalChunkWithExtensionWithTrailers() throws Exception
    {
        String request = "POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "a\r\n" +
            "0123456789\r\n" +
            "0;ext\r\n" +
            "Trailer: value\r\n" +
            "\r\n";
        HttpTester.Response response = HttpTester.parseResponse(_connector.getResponse(request));

        assertThat(response.getStatus(), equalTo(HttpStatus.OK_200));
        assertThat(response.getContent(), equalTo("0123456789"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1;a=\"\r\n", "1;a=\"\n", "1;a=\"\\\r\n"})
    public void testQuotedExtensionWithLineTerminatorCannotSmuggleRequest(String chunkSizeLine) throws Exception
    {
        // A line terminator inside a quoted chunk extension value must not end the
        // chunk size line, otherwise the remaining bytes are parsed as a new request.
        String request = "POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            chunkSizeLine +
            "X\r\n" +
            "0\r\n" +
            "\r\n" +
            "GET /smuggled HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "\r\n" +
            "\"\r\n" +
            "Y\r\n" +
            "0\r\n" +
            "\r\n";

        LocalConnector.LocalEndPoint endPoint = _connector.executeRequest(request);
        endPoint.waitUntilClosedOrIdleFor(1, TimeUnit.SECONDS);
        String output = endPoint.takeOutputString();

        assertThat(_handled, contains("/"));
        assertThat(output, not(containsString("/smuggled")));
        HttpTester.Response response = HttpTester.parseResponse(output);
        assertThat(response.getStatus(), equalTo(HttpStatus.BAD_REQUEST_400));
        assertThat(response.getContent(), containsString("Early EOF"));
    }

    @Test
    public void testChunkNotTerminatedByLineTerminator() throws Exception
    {
        // The chunk data must be exactly followed by a line terminator.
        String request = "POST / HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Transfer-Encoding: chunked\r\n" +
            "\r\n" +
            "5\r\n" +
            "123450\r\n" +
            "\r\n" +
            "GET /smuggled HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "\r\n";

        LocalConnector.LocalEndPoint endPoint = _connector.executeRequest(request);
        endPoint.waitUntilClosedOrIdleFor(1, TimeUnit.SECONDS);
        String output = endPoint.takeOutputString();

        assertThat(_handled, contains("/"));
        assertThat(output, not(containsString("/smuggled")));
        HttpTester.Response response = HttpTester.parseResponse(output);
        assertThat(response.getStatus(), equalTo(HttpStatus.BAD_REQUEST_400));
        assertThat(response.getContent(), containsString("Early EOF"));
    }
}
