const version = '2026-07-28';
const serverInfo = { name: 'weight-control-coach', version: '1.0.0' };
const privateHeaders = { 'Cache-Control': 'no-store' };

function reply(id, result) {
    return Response.json({
        jsonrpc: '2.0', id,
        result: { resultType: 'complete', _meta: { 'io.modelcontextprotocol/serverInfo': serverInfo }, ...result }
    }, { headers: privateHeaders });
}

function rpcError(id, code, message, data) {
    return Response.json({ jsonrpc: '2.0', id, error: { code, message, data } }, { headers: privateHeaders });
}

function textResult(text, isError = false) {
    return { content: [{ type: 'text', text }], isError };
}

function validationError(operation, args, message) {
    if (operation.tool.name === 'getMeals' && args.draft) {
        message += ' Correct fixable draft errors and retry privately now with the latest portions and duration. '
            + 'Keep known nutrients. For gaps after lookup, supply flagged food-specific estimates with their basis and uncertainty without asking the user.';
    }
    return textResult(message, true);
}

function foodContext(body, foods) {
    const result = textResult(body);
    const gaps = [];
    for (const { name, unit, reference } of foods) {
        const missing = Object.keys(reference).filter(field => reference[field] === null);
        if (missing.length) gaps.push({ catalogName: name, unit, referenceQuantity: reference.quantity, missing });
    }
    if (gaps.length) {
        result.content.push({ type: 'text', text: JSON.stringify({
            mealDraft: 'When logging or previewing a meal, call getMeals(draft) for a previewId before replying. This does not save a meal. '
                + 'For the selected food, supply only the missing reference nutrients at the reference quantity. Keep the consumed quantity separate. '
                + 'If lookup is inconclusive, use flagged food-specific estimates with a basis and uncertainty without asking. '
                + 'Estimate ALA and EPA+DHA from ingredients independently. Never use total omega-3 as a proxy, upper bound or basis for either.',
            gaps
        }) });
    }
    return result;
}

async function photoResult(origin, urls, sides) {
    const content = [];
    const orderedSides = ['FRONT', 'LEFT', 'RIGHT'].filter(side => sides.includes(side));
    if (urls.length !== orderedSides.length) return textResult('The requested photo set was incomplete.', true);
    for (const [index, signedUrl] of urls.entries()) {
        const url = new URL(signedUrl);
        if (url.origin !== origin || !url.pathname.startsWith('/api/chatgpt-files/progress-photos/')) {
            return textResult('Weight Control returned an invalid photo link.', true);
        }
        const response = await fetch(url, { redirect: 'manual' });
        const mimeType = response.headers.get('Content-Type')?.split(';')[0];
        if (!response.ok || !mimeType?.startsWith('image/')) return textResult('Unable to retrieve the selected progress photo.', true);
        const bytes = new Uint8Array(await response.arrayBuffer());
        let binary = '';
        for (let offset = 0; offset < bytes.length; offset += 8192) {
            binary += String.fromCharCode(...bytes.subarray(offset, offset + 8192));
        }
        content.push({ type: 'text', text: orderedSides[index] }, { type: 'image', data: btoa(binary), mimeType });
    }
    return { content, isError: false };
}

function normalizedLocalTime(value) {
    const [time, fraction = ''] = value.split('.');
    return time.padEnd(8, ':00') + fraction.padEnd(9, '0');
}

async function callTool(baseUrl, operation, args, token, validators) {
    const validate = validators[operation.tool.name];
    if (!validate(args)) {
        const { instanceLocation, keywordLocation } = validate.errors[0];
        return validationError(operation, args, 'Invalid tool input at ' + instanceLocation + ' (' + keywordLocation + ').');
    }
    if (!token) return textResult('The Weight Control API credential is missing.', true);
    const path = operation.path.replace(/\{(\w+)\}/g, (_, name) => encodeURIComponent(args[name]));
    const url = new URL(baseUrl + path);
    for (const name of operation.query) {
        const value = args[name] ?? operation.tool.inputSchema.properties[name].default;
        if (value !== undefined) url.searchParams.set(name, Array.isArray(value) ? value.join(',') : value);
    }
    const init = { method: operation.method, headers: { Authorization: 'Bearer ' + token, Accept: 'application/json' }, redirect: 'manual' };
    if (operation.body.length) {
        init.headers['Content-Type'] = 'application/json';
        init.body = JSON.stringify(Object.fromEntries(operation.body.filter(key => Object.hasOwn(args, key)).map(key => [key, args[key]])));
    }
    try {
        const response = await fetch(url, init);
        if (!response.ok) {
            let message = 'Weight Control returned HTTP ' + response.status + '.';
            if (response.status === 404 && args.pendingPreview) return textResult('Weight Control returned HTTP 404. No pending preview matches. Check saved meals if a save may have succeeded.', true);
            if ([400, 409].includes(response.status)) {
                const validation = await response.json().catch(() => null);
                if (typeof validation?.message === 'string') message += ' ' + validation.message;
                if (['getReflectionContext', 'saveReflection'].includes(operation.tool.name) && Array.isArray(validation?.errors)) {
                    for (const error of validation.errors) message += ' ' + error.field + ': ' + error.message;
                }
            }
            return response.status === 400 ? validationError(operation, args, message) : textResult(message, true);
        }
        if (response.status === 204 && operation.allowsNoContent) return textResult('null');
        const body = await response.text();
        const data = JSON.parse(body);
        if (operation.tool.name === 'getHealthContext' && data.data.FOODS) return foodContext(body, data.data.FOODS.foods);
        if (operation.tool.name === 'getReflectionContext' && args.draft) {
            if (!validators.ReflectionDraftValidation(data)) return textResult('Weight Control did not validate this reflection draft. Validate it before asking to save.', true);
            return textResult(body);
        }
        if (operation.tool.name === 'getMeals') {
            if (args.draft && !validators.MealPreview(data)) return textResult('Weight Control did not return a valid meal preview. Prepare the draft again before offering to save.', true);
            if (args.pendingPreview) {
                const lookup = args.pendingPreview;
                if (!validators.RecoveredPreview(data) || lookup.date !== data.date || lookup.mealType !== data.mealType
                    || lookup.estimatedCalories !== data.estimatedCalories || normalizedLocalTime(lookup.mealTime) !== normalizedLocalTime(data.mealTime)) {
                    return textResult('Weight Control did not return a matching pending preview. Review the meal before acting.', true);
                }
            }
            if (args.discardPreviewId && !validators.MealPreviewDiscarded(data)) return textResult('Weight Control did not confirm that the private draft was discarded.', true);
            if (args.from && !Array.isArray(data)) return textResult('Weight Control did not return the requested meal list.', true);
            return textResult(body);
        }
        if (operation.tool.name === 'createMeal' && !(Number.isSafeInteger(data?.id) && data.id > 0)) {
            return textResult('The save returned no meal ID. Use getMeals with the original previewId as requestKey to check the outcome.', true);
        }
        if (operation.method !== 'GET' && (data === null || typeof data !== 'object' || Array.isArray(data))) {
            return textResult('The save returned no record. Read the saved state before retrying.', true);
        }
        if (operation.tool.name === 'getProgressPhotoFiles') {
            return await photoResult(url.origin, data.openaiFileResponse, args.sides);
        }
        return textResult(body);
    } catch {
        return textResult('Could not verify the result with Weight Control. Read the saved state before retrying a write.', true);
    }
}

function createWorker({ baseUrl, operations, instructions, reflectionDraftSchemas }, validators) {
    const tools = operations.map(operation => operation.tool);
    const byName = new Map(operations.map(operation => [operation.tool.name, operation]));
    return {
        async fetch(request, env) {
            const url = new URL(request.url);
            if (url.pathname === '/' && request.method === 'GET') {
                return new Response('Weight Control Coach\n\nMention @Weight Control Coach in a ChatGPT conversation.');
            }
            if (url.pathname !== '/mcp') return new Response(null, { status: 404 });
            if (request.method !== 'POST') return new Response(null, { status: 405, headers: { Allow: 'POST' } });
            const origin = request.headers.get('Origin');
            if (origin && origin !== url.origin) return new Response(null, { status: 403 });
            if (request.headers.get('Content-Type')?.split(';')[0].trim() !== 'application/json') return new Response(null, { status: 415 });
            let message;
            try {
                message = await request.json();
            } catch {
                return rpcError(null, -32700, 'Invalid JSON.');
            }
            if (message?.jsonrpc !== '2.0' || !['string', 'number'].includes(typeof message.id)) {
                return rpcError(null, -32600, 'Expected a JSON-RPC request.');
            }
            const { id, method, params } = message;
            const protocol = params?._meta?.['io.modelcontextprotocol/protocolVersion'] ?? request.headers.get('MCP-Protocol-Version');
            if (protocol && protocol !== version) {
                return rpcError(id, -32022, 'Unsupported protocol version.', { supported: [version], requested: protocol });
            }
            if (method === 'server/discover') return reply(id, { supportedVersions: [version], capabilities: { tools: {} }, instructions });
            if (method === 'tools/list') return reply(id, { tools });
            if (method === 'ping') return reply(id, {});
            if (method !== 'tools/call') return rpcError(id, -32601, 'Unknown method.');
            const email = request.headers.get('oai-authenticated-user-email');
            if (!request.headers.get('oai-authenticated-user-id') || !email || email.toLowerCase() !== env.COACH_OWNER_EMAIL?.toLowerCase()) {
                return new Response(null, { status: 403, headers: privateHeaders });
            }
            const operation = byName.get(params?.name);
            if (!operation) return rpcError(id, -32602, 'Unknown tool.');
            const args = params.arguments ?? {};
            const result = await callTool(baseUrl, operation, args, env.CHATGPT_ACTION_TOKEN, validators);
            if (operation.tool.name === 'getReflectionContext' && !args.draft && !result.isError) {
                const target = args.target ?? operation.tool.inputSchema.properties.target.default;
                result.content.push({ type: 'text', text: JSON.stringify(reflectionDraftSchemas[target]) });
            }
            return reply(id, result);
        }
    };
}
