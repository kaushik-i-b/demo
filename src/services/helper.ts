export const fetchWrapper = {
    get,
    post,
    put,
    graph,
    delete: _delete
};

let token = sessionStorage.getItem("msal.idtoken");
let graphApiToken = sessionStorage.getItem("graphToken")

function get(url:string) {
    const requestOptions = {
        method: 'GET',
        headers: {
            Authorization :'Bearer '+token,
            'Content-Type': 'application/json'
        }
    };
    return fetch(url, requestOptions).then(handleResponse);
}

function post(url:string, body: any) {
    const requestOptions = {
        method: 'POST',
        headers: {
            Authorization :'Bearer '+token,
            'Content-Type': 'application/json'
        },
        body: JSON.stringify(body)
    };
    return fetch(url, requestOptions).then(handleResponse);
}

function put(url:string) {
    const requestOptions = {
        method: 'post',
        headers: {
            Authorization :'Bearer '+token,
            'Content-Type': 'application/json' },
        body: null
    };
    return fetch(url, requestOptions).then(handleResponse);
}

// prefixed with underscored because delete is a reserved word in javascript
function _delete(url:string) {
    const requestOptions = {
        method: 'DELETE'
    };
    return fetch(url, requestOptions).then(handleResponse);
}

function graph(url: RequestInfo) {
    const requestOptions = {
        method: 'GET',
        headers: {
            Authorization :'Bearer '+graphApiToken
        }
    };
    return fetch(url, requestOptions).then(handleResponseBlob);
}

// helper functions

function handleResponse(response: { text: () => Promise<string>; ok: any; statusText: any; }) {
    return response.text().then((text: string) => {
        let data = text && JSON.parse(text);

        console.log(data);
        if (!response.ok) {
            const error = (data && data.message) || response.statusText;
            return Promise.reject(error);
        }
        return data;
    });
}

function handleResponseBlob(response: { blob: () => Promise<any>; ok: any; statusText: any; }){
    return response.blob().then(r => {
        let data = URL.createObjectURL(r);

        console.log(data);
        if (!response.ok) {
            const error = (data) || response.statusText;
            return Promise.reject(error);
        }
        return data;
    });
}