import * as msal from 'msal';
// Default to the 3rd party ID used in internal environments
const clientId = process.env.MMR_CLIENTID || '26082e38-4129-4c55-9a82-d7f9545179a5';

const isDevEnv = clientId === '26082e38-4129-4c55-9a82-d7f9545179a5';
const graphInteractiveLogin = process.env.MMR_GRAPH_INTERACTIVE_LOGIN || 'true';

// TODO [danilop] Get the list of scopes approved for the app to use here instead
// of the default one. With a specific list the app will be able to request other
// scopes at the same time (e.g. like graph/user.read)
// TODO [danilop] Also get the list of scopes approved for graph to get more data
// for other users profiles (to add in ticket messages from others for example)
export const scopes = {
    app: `${clientId}/.default`,
    graph: 'https://graph.microsoft.com/User.Read',
    graphUserReadAll: 'https://graph.microsoft.com/User.Read.All',
    graphGroupReadAll: 'https://graph.microsoft.com/Group.Read.All'
};

// Use the base URL as the redirect URI
const redirectUri = window.location.origin ||
    (window.location.protocol + '//' + window.location.hostname +
        (window.location.port ? ':' + location.port : ''));
const state = (window.location.pathname + window.location.search) || '';

const config = {
    auth: {
        clientId,
        redirectUri
    }
};


const authClient = new msal.UserAgentApplication(config);
const requestSettings = { scopes: [scopes.app], state };

const isAadCallback = () => {
    return authClient.urlContainsHash(window.location.hash || '');
};

const performLogin =  (appCallback:any, route:string) => {
    const account = authClient.getAccount();
    if (!isAadCallback() && !account) {
        if (graphInteractiveLogin === 'true' && !isDevEnv) {
            authClient.loginRedirect({ scopes: [scopes.graph, scopes.graphGroupReadAll, scopes.graphUserReadAll], state });
        } else {
            authClient.loginRedirect(requestSettings);
        }
        return;
    }

    // Don't load the the root component if the app is running
    // in an iframe (during a silent token refresh)
    const isIframe = window !== window.top;
    if (!isIframe && !!account) {
        const request = { ...requestSettings };
        try {
            // acquire app token using clientId scope to access BE api's
            authClient.acquireTokenSilent(request).then(r => {sessionStorage.setItem("userInfo",JSON.stringify(r))});
            // acquire graph token using graph scope to access graph endpoints
            request.scopes = [scopes.graph];
            authClient.acquireTokenSilent(request).then(r => {sessionStorage.setItem("graphToken",r.accessToken)});
            // If in case the token are null/ calls don't fail let the app initialize and api calls will fail and the error page is shown
            appCallback(route);
        } catch (err) {
            authClient.acquireTokenRedirect(request);
        }
    }
};

export const login =  (appCallback:any )=> {
    // Check and process any data in the URL from an AAD redirect
    authClient.handleRedirectCallback( (error, response) => {
        // TODO [danilop] Show an error page without the header that has user info
        // and links meant for authenticated users.
        // Also bootstrap telemetry earlier in the call flow to log these errors
        // in the service
        if (error) {
            return;
        }

        if (response) {
            performLogin(appCallback, response.accountState);
        }
    });

    // Get the user token or redirect to sign in when the app is loaded directly
    // instead of as a result of an AAD redirect after an auth loop
    if (!isAadCallback()) {
        performLogin(appCallback, '');
    }
};

export const logOut = ()=> {
    authClient.logout();
};



